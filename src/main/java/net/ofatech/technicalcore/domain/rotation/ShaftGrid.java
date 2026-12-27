package net.ofatech.technicalcore.domain.rotation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.ofatech.technicalcore.domain.energy.Device;
import net.ofatech.technicalcore.domain.energy.Shares;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Line;

/**
 * The turning power of one block grid: its lines, and the engines and machines on them. Not thread safe: use it on the
 * world thread.
 */
public final class ShaftGrid {

    /** One joule in the unit of force x speed x milliseconds. */
    private static final long JOULE = LineSpeed.ONE_RPM * 60_000;

    /** shortcut: a longer tick counts as this long, because more would overflow; split the step if that matters. */
    private static final int MAX_MILLIS = 5_000;

    private static final long OVERLOAD_MILLIS = 10_000;

    private static final class Attached<D extends Device> {
        private final D device;
        private final long force;
        /** The part of the next joule that already turned past, in units of 1 / {@link #JOULE}. */
        private long rest;

        private Attached(D device, long force) {
            this.device = device;
            this.force = force;
        }
    }

    private final ShaftLines lines = new ShaftLines();
    private final Map<BlockPos, Attached<Motor>> motors = new HashMap<>();
    private final Map<BlockPos, Attached<Device>> machines = new HashMap<>();

    private final Map<BlockPos, Fuse> fuses = new HashMap<>();

    /** How often a fuse was chosen for, for tests: it walks the whole line once per fuse. */
    int picks;

    /** Read the lines here. Change them only through this grid. */
    public ShaftLines lines() {
        return lines;
    }

    public void add(BlockPos pos, Part part) {
        lines.add(pos, part);
    }

    /** Makes the part here an engine. */
    public void addMotor(BlockPos pos, Engine engine, Motor motor) {
        lines.addEngine(pos, engine);
        motors.put(pos, new Attached<>(motor, engine.ratedForce()));
    }

    /**
     * Makes the part here a machine.
     *
     * @param force joules per turn it needs, also when it has nothing to do
     */
    public void addMachine(BlockPos pos, long force, Device machine) {
        lines.addLoad(pos, force);
        machines.put(pos, new Attached<>(machine, force));
    }

    /** Makes the part here a closed fuse. */
    public void addFuse(BlockPos pos, Fuse fuse) {
        fuses.put(pos, fuse);
    }

    public void remove(BlockPos pos) {
        lines.remove(pos);
        motors.remove(pos);
        machines.remove(pos);
        fuses.remove(pos);
    }

    /**
     * Moves the energy of one step. A line whose engines or machines fail is paused alone; the others go on.
     *
     * @param now milliseconds on a clock that never goes back
     * @return the lines that were paused in this step
     */
    public List<Line> step(int millis, long now) {
        lines.update(now);
        int counted = Math.min(millis, MAX_MILLIS);
        List<Line> paused = new ArrayList<>();
        for (Line line : lines.all()) {
            if (lines.pausedBy(line) != null) {
                continue;
            }
            try {
                step(line, counted);
                openFuse(line, now);
            } catch (RuntimeException | LinkageError e) {
                lines.pause(line, e);
                paused.add(line);
            }
        }
        return paused;
    }

    private void openFuse(Line line, long now) {
        if (!lines.overloadedFor(line, OVERLOAD_MILLIS, now)) {
            return;
        }
        Set<BlockPos> onLine =
                fuses.keySet().stream().filter(line.members()::contains).collect(Collectors.toSet());
        if (onLine.isEmpty() || !endsLoaded(line, fuses.get(onLine.iterator().next()))) {
            return;
        }
        picks++;
        FuseChoice.pick(lines, line, onLine).ifPresent(pick -> {
            LineSpeed speed = lines.speed(line);
            // Told first: a fuse that fails stays closed and pauses the line.
            fuses.get(pick.fuse()).open(pick.kept(), speed.load(), speed.force());
            fuses.remove(pick.fuse());
            lines.setFaces(pick.fuse(), Part.end(pick.kept()).joints());
        });
    }

    private boolean endsLoaded(Line line, Fuse fuse) {
        return line.members().stream()
                .allMatch(pos -> lines.graph().openFaces(pos).stream()
                        .map(pos::next)
                        .allMatch(next -> line.members().contains(next) || fuse.loaded(next)));
    }

    private void step(Line line, int millis) {
        List<BlockPos> engines = lines.engines(line);
        for (BlockPos pos : engines) {
            Motor motor = motors.get(pos).device;
            if (motor.byHand()) {
                lines.setForceByHand(pos, motor.force());
            } else {
                lines.setForce(pos, motor.force());
            }
        }
        if (lines.speed(line).state() != LineSpeed.State.TURNING) {
            return;
        }
        List<Attached<Motor>> givers = new ArrayList<>();
        List<Attached<Device>> takers = new ArrayList<>();
        List<Long> offers = new ArrayList<>();
        List<Long> demands = new ArrayList<>();
        for (BlockPos pos : engines) {
            if (lines.helps(pos)) {
                Attached<Motor> motor = motors.get(pos);
                givers.add(motor);
                // Its force now, because the line may still turn with the force it read some seconds ago.
                offers.add(Math.min(motor.device.offer(), turned(motor, motor.device.force(), pos, millis)));
            }
        }
        for (BlockPos pos : lines.loads(line)) {
            Attached<Device> machine = machines.get(pos);
            takers.add(machine);
            demands.add(Math.min(machine.device.demand(), turned(machine, machine.force, pos, millis)));
        }
        long moved = Math.min(sum(offers), sum(demands));
        long[] taken = split(moved, offers);
        long[] given = split(moved, demands);
        for (int i = 0; i < taken.length; i++) {
            givers.get(i).device.take(taken[i]);
        }
        for (int i = 0; i < given.length; i++) {
            takers.get(i).device.receive(given[i]);
        }
    }

    /** @return the whole joules that force x turns makes in this step */
    private long turned(Attached<?> attached, long force, BlockPos pos, int millis) {
        long work = force * Math.abs(lines.speedOf(pos)) * millis + attached.rest;
        attached.rest = work % JOULE;
        return work / JOULE;
    }

    private static long sum(List<Long> amounts) {
        return amounts.stream().mapToLong(Long::longValue).sum();
    }

    private static long[] split(long total, List<Long> amounts) {
        return Shares.split(total, amounts.stream().mapToLong(Long::longValue).toArray());
    }
}
