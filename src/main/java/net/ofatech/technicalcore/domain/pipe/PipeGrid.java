package net.ofatech.technicalcore.domain.pipe;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.line.Line;
import net.ofatech.technicalcore.domain.line.Lines;
import net.ofatech.technicalcore.domain.machine.Access;

/**
 * The pipes of one block grid. They hold nothing: whatever moves goes from one container to the other at once. Not
 * thread safe: use it on the world thread.
 */
public final class PipeGrid {

    /** Finds what is beside a pipe. Asked on every try, because the block or the rights may have changed. */
    @FunctionalInterface
    public interface Neighbours {

        /** @return null if there is nothing the pipe may use now */
        Container find(BlockPos pipe, Face face);

        /**
         * A call on what was found there threw.
         *
         * @return true if it is not ours, so only it is left out; false to pause the line
         */
        default boolean failed(BlockPos pipe, Face face, Throwable error) {
            return false;
        }

        /** For a block that holds more than one kind. */
        default Container find(BlockPos pos, Face face, String cargo) {
            return find(pos, face);
        }
    }

    /** How many pairs of slot and target one try looks at, so that a huge storage room cannot slow down a step. */
    static final int LOOKS_PER_TRY = 64;

    private static final int MILLIS_PER_TRY = 1_000;
    private static final int LONGEST_WAIT = 8_000;
    /** Pipes that load together start this far apart, so they do not all work in the same step. */
    private static final int MILLIS_APART = 50;

    private record Port(BlockPos pos, Face face, Filter filter) {}

    private static final class Pull {
        private final Port port;
        private final PipeType rate;
        /** A pipe of several kinds pulls each on its own. */
        private final String cargo;

        private long nextTry;
        private int wait = MILLIS_PER_TRY;
        /** Where the next look goes on: the slot, and how many of its targets were already tried. */
        private int slot;

        private int target;
        /** How many slots in a row had nothing that could move. */
        private int slotsDone;

        private Pull(Port port, PipeType rate, String cargo, long nextTry) {
            this.port = port;
            this.rate = rate;
            this.cargo = cargo;
            this.nextTry = nextTry;
        }

        private void nextSlot() {
            slot++;
            target = 0;
            slotsDone++;
        }
    }

    /** Targets that take turns. */
    private static final class Targets {
        private final List<Port> ports = new ArrayList<>();
        private int first;

        private Port get(int index) {
            return ports.get((first + index) % ports.size());
        }

        private void served(int index) {
            first = (first + index + 1) % ports.size();
        }
    }

    /** What is known about a line. */
    private static final class Known {
        /** Null means the ports have to be collected again. */
        private List<Pull> pulls;

        private final Map<String, Targets> named = new HashMap<>();
        private final Targets others = new Targets();
        private Throwable pausedBy;
    }

    private record Pipe(List<Pull> pulls, List<Port> pushes) {}

    private static final Targets NO_TARGETS = new Targets();

    private final Lines lines = new Lines();
    private final Map<BlockPos, Pipe> pipes = new HashMap<>();
    private final Map<Line, Known> known = new LinkedHashMap<>();
    private long clock;
    private int added;

    /**
     * Adds a pipe. It joins its neighbours at the next step. To change one, remove it and add it again.
     *
     * @param faces a face that is missing connects
     */
    public void add(BlockPos pos, PipeType rate, Access access, Map<Face, PipeFace> faces) {
        Object group = access.closed() ? Objects.requireNonNullElse(access.owner(), pos) : "open";
        Map<Face, Object> joints = new EnumMap<>(Face.class);
        List<Pull> pulls = new ArrayList<>();
        List<Port> pushes = new ArrayList<>();
        for (Face face : Face.values()) {
            PipeFace setting = faces.getOrDefault(face, PipeFace.CONNECT);
            Port port = new Port(pos, face, setting.filter());
            switch (setting.mode()) {
                case CONNECT -> joints.put(face, group);
                case PULL -> {
                    for (String cargo : rate.cargoes().stream().sorted().toList()) {
                        int apart = (added++ % (MILLIS_PER_TRY / MILLIS_APART) + 1) * MILLIS_APART;
                        pulls.add(new Pull(port, rate, cargo, clock + apart));
                    }
                }
                case PUSH -> pushes.add(port);
                case CLOSED -> {}
            }
        }
        lines.add(pos, joints);
        pipes.put(pos, new Pipe(pulls, pushes));
    }

    public void remove(BlockPos pos) {
        if (pipes.remove(pos) == null) {
            throw new DomainException("There is no pipe at " + pos);
        }
        Line line = lines.lineAt(pos);
        lines.remove(pos);
        if (line != null) {
            known.put(line, new Known());
            if (line.members().isEmpty()) {
                known.remove(line);
            }
        }
    }

    /** @return the pipe's line, or null if there is no pipe or it was added after the last step */
    public Line lineAt(BlockPos pos) {
        return lines.lineAt(pos);
    }

    public List<Line> all() {
        return List.copyOf(known.keySet());
    }

    /** @return the error that paused the line, or null */
    public Throwable pausedBy(Line line) {
        return known.get(line).pausedBy;
    }

    public void resume(Line line) {
        known.get(line).pausedBy = null;
    }

    /**
     * Joins and cuts lines, then moves what is due. A line that fails is paused alone; the others go on.
     *
     * @return the lines that were paused in this step
     */
    public List<Line> step(int millis, Neighbours neighbours) {
        clock += millis;
        update();
        List<Line> paused = new ArrayList<>();
        known.forEach((line, state) -> {
            if (state.pausedBy != null) {
                return;
            }
            try {
                for (Pull pull : state.pulls) {
                    if (clock >= pull.nextTry) {
                        attempt(state, pull, neighbours);
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                state.pausedBy = e;
                paused.add(line);
            }
        });
        return paused;
    }

    private void update() {
        lines.update(new Lines.Changes() {
            @Override
            public void created(Line line) {
                known.put(line, new Known());
            }

            @Override
            public void split(Line from, Line piece) {
                known.put(from, new Known());
                known.put(piece, new Known());
            }

            @Override
            public void joined(Line into, Line gone) {
                known.remove(gone);
                known.put(into, new Known());
            }
        });
        known.forEach((line, state) -> {
            if (state.pulls == null) {
                collect(line, state);
            }
        });
    }

    private void collect(Line line, Known state) {
        state.pulls = new ArrayList<>();
        line.members().stream().sorted().map(pipes::get).forEach(pipe -> {
            state.pulls.addAll(pipe.pulls);
            for (Port port : pipe.pushes) {
                if (port.filter.names()) {
                    port.filter.ids().stream()
                            .distinct()
                            .forEach(id -> state.named
                                    .computeIfAbsent(id, key -> new Targets())
                                    .ports
                                    .add(port));
                } else {
                    state.others.ports.add(port);
                }
            }
        });
        // There may be a new target, so a long wait ends, but the pulls stay apart.
        for (Pull pull : state.pulls) {
            pull.wait = MILLIS_PER_TRY;
            pull.nextTry = clock + Math.max(0, pull.nextTry - clock) % MILLIS_PER_TRY;
            pull.slotsDone = 0;
        }
    }

    private void attempt(Known line, Pull pull, Neighbours neighbours) {
        Container there = neighbours.find(pull.port.pos, pull.port.face, pull.cargo);
        Container source = there != null
                        && guarded(neighbours, pull.port, () -> there.cargo().equals(pull.cargo), false)
                ? there
                : null;
        int slots = source == null ? 0 : guarded(neighbours, pull.port, source::slots, 0);
        Object from = source == null ? null : guarded(neighbours, pull.port, source::identity, null);
        if (from == null) {
            slots = 0;
        }
        Function<Port, Optional<Container>> find = port -> {
            Container target = neighbours.find(port.pos, port.face, pull.cargo);
            return Optional.ofNullable(target)
                    .filter(it -> guarded(
                            neighbours,
                            port,
                            () -> it.cargo().equals(pull.cargo)
                                    && !it.identity().equals(from),
                            false));
        };
        Map<Port, Optional<Container>> found = new HashMap<>();
        long most = source == null ? 0 : pull.rate.perSecond(pull.cargo);
        long left = most;
        for (int looks = 0; looks < LOOKS_PER_TRY && left > 0 && pull.slotsDone < slots; looks++) {
            if (pull.slot >= slots) {
                pull.slot = 0;
                pull.target = 0;
            }
            int slot = pull.slot;
            String id = guarded(neighbours, pull.port, () -> source.offered(slot), null);
            Targets named = line.named.getOrDefault(id, NO_TARGETS);
            int targets = named.ports.size() + line.others.ports.size();
            if (id == null || !pull.port.filter.accepts(id) || pull.target >= targets) {
                pull.nextSlot();
                continue;
            }
            boolean byName = pull.target < named.ports.size();
            Targets group = byName ? named : line.others;
            int index = byName ? pull.target : pull.target - named.ports.size();
            Port port = group.get(index);
            pull.target++;
            if (!port.filter.accepts(id)) {
                continue;
            }
            Optional<Container> target = found.computeIfAbsent(port, find);
            long moved = 0;
            if (target.isPresent()) {
                try {
                    moved = source.move(pull.slot, left, target.get());
                } catch (RuntimeException | LinkageError | StackOverflowError | AssertionError e) {
                    // Which of the two threw is not known, so whichever is not ours is named.
                    if (!neighbours.failed(port.pos, port.face, e)
                            && !neighbours.failed(pull.port.pos, pull.port.face, e)) {
                        throw e;
                    }
                }
            }
            if (moved > 0) {
                left -= moved;
                group.served(index);
                pull.target = 0;
                pull.slotsDone = 0;
            }
        }
        plan(pull, left < most, slots);
    }

    private static <T> T guarded(Neighbours neighbours, Port port, Supplier<T> call, T otherwise) {
        try {
            return call.get();
        } catch (RuntimeException | LinkageError | StackOverflowError | AssertionError e) {
            if (neighbours.failed(port.pos, port.face, e)) {
                return otherwise;
            }
            throw e;
        }
    }

    private void plan(Pull pull, boolean moved, int slots) {
        if (moved) {
            // The next try starts at another slot, so one that is always full does not hold up the rest.
            pull.nextSlot();
            pull.slotsDone = 0;
            pull.wait = MILLIS_PER_TRY;
            pull.nextTry = clock + MILLIS_PER_TRY;
        } else if (pull.slotsDone >= slots) {
            pull.slotsDone = 0;
            pull.nextTry = clock + pull.wait;
            pull.wait = Math.min(2 * pull.wait, LONGEST_WAIT);
        } else {
            pull.nextTry = clock + MILLIS_PER_TRY;
        }
    }
}
