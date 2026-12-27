package net.ofatech.technicalcore.domain.rotation;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.line.Line;
import net.ofatech.technicalcore.domain.line.Lines;
import net.ofatech.technicalcore.domain.rotation.Gearing.Turn;
import net.ofatech.technicalcore.domain.rotation.SpeedChoice.Pull;

/**
 * The turning lines of one grid and how fast they turn. A line is calculated again only after something on it changed.
 * Not thread safe: use it on the world thread.
 */
public final class ShaftLines {

    private static final class Drive {
        private final Engine engine;
        private long force;

        private Drive(Engine engine) {
            this.engine = engine;
        }
    }

    /** What is known about a line. Null means it has to be calculated again. */
    private static final class Known {
        private Gearing gearing;
        private LineSpeed speed;
        /** Whether an engine changed its force since the speed was calculated. */
        private boolean forceChanged;
        /** When the next change of force counts. */
        private long nextRead = Long.MIN_VALUE;

        private List<BlockPos> engines = List.of();
        private List<BlockPos> loads = List.of();
        private Throwable pausedBy;
        private long overloadedSince = NOT_OVERLOADED;
    }

    private static final long NOT_OVERLOADED = -1;

    /** Engines such as wind change all the time, so a line reads them only this often. Not for {@link #setForceByHand}. */
    static final long MILLIS_BETWEEN_READS = 5_000;

    private final Lines lines = new Lines();
    private final Map<BlockPos, Part> parts = new HashMap<>();
    private final Map<BlockPos, Drive> engines = new HashMap<>();
    private final Map<BlockPos, Long> loads = new HashMap<>();
    private final Map<Line, Known> known = new LinkedHashMap<>();

    /** Adds a part. It joins its neighbours at the next update. */
    public void add(BlockPos pos, Part part) {
        lines.add(pos, part.joints());
        parts.put(pos, part);
    }

    /** Makes the part here an engine. It gives nothing until {@link #setForce}. */
    public void addEngine(BlockPos pos, Engine engine) {
        requirePart(pos);
        engines.put(pos, new Drive(engine));
        changed(pos);
    }

    /**
     * Call it as often as the force changes. The line reads it at most every 5 seconds, then with the newest value.
     *
     * @param force joules per turn the engine here gives now, 0 if it does not run
     */
    public void setForce(BlockPos pos, long force) {
        Drive drive = engines.get(pos);
        if (drive == null) {
            throw new DomainException("There is no engine at " + pos);
        }
        Guard.inRange(force, 0, drive.engine.ratedForce(), "force");
        if (drive.force != force) {
            drive.force = force;
            Known state = known.get(lines.lineAt(pos));
            if (state != null) {
                state.forceChanged = true;
            }
        }
    }

    /**
     * For an engine that a player turns: a change counts at the next update, because a press can be over before the 5
     * seconds are. The same force again is no change.
     */
    void setForceByHand(BlockPos pos, long force) {
        Drive drive = engines.get(pos);
        long before = drive == null ? force : drive.force;
        setForce(pos, force);
        Known state = known.get(lines.lineAt(pos));
        if (before != force && state != null) {
            state.nextRead = Long.MIN_VALUE;
        }
    }

    /** @param force joules per turn the part here needs, also when it has nothing to do */
    public void addLoad(BlockPos pos, long force) {
        requirePart(pos);
        Guard.inRange(force, 1, Engine.MAX_FORCE, "force");
        loads.put(pos, force);
        changed(pos);
    }

    /** Takes out the part here with its engine or load. */
    public void remove(BlockPos pos) {
        requirePart(pos);
        Line line = lines.lineAt(pos);
        lines.remove(pos);
        parts.remove(pos);
        engines.remove(pos);
        loads.remove(pos);
        if (line != null) {
            known.put(line, new Known());
            if (line.members().isEmpty()) {
                known.remove(line);
            }
        }
    }

    /**
     * Joins and cuts lines and calculates the speed of every line that changed.
     *
     * @param now milliseconds on a clock that never goes back
     */
    public void update(long now) {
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
            if (state.gearing == null) {
                state.gearing = Gearing.of(line, lines, parts);
            }
            if (state.forceChanged && now >= state.nextRead) {
                state.speed = null;
                state.nextRead = now + MILLIS_BETWEEN_READS;
            }
            if (state.speed == null) {
                state.engines = sorted(line, engines);
                state.loads = sorted(line, loads);
                state.speed = choose(state);
                state.forceChanged = false;
            }
        });
    }

    /** @return the part's line, or null if there is no part or it was added after the last update */
    public Line lineAt(BlockPos pos) {
        return lines.lineAt(pos);
    }

    /** Replaces the open faces and what each of them is, for example closing a side cuts a shaft connection. */
    public void setFaces(BlockPos pos, Map<Face, ?> kinds) {
        lines.setFaces(pos, kinds);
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

    void pause(Line line, Throwable cause) {
        known.get(line).pausedBy = cause;
        known.get(line).overloadedSince = NOT_OVERLOADED;
    }

    /**
     * Counts how long the line has been overloaded without a break. A line that changed starts again.
     *
     * @return whether that reached the given time; the count then starts again
     */
    boolean overloadedFor(Line line, long millis, long now) {
        Known state = known.get(line);
        if (state.speed.state() != LineSpeed.State.OVERLOADED) {
            state.overloadedSince = NOT_OVERLOADED;
        } else if (state.overloadedSince == NOT_OVERLOADED) {
            state.overloadedSince = now;
        } else if (now - state.overloadedSince >= millis) {
            state.overloadedSince = now;
            return true;
        }
        return false;
    }

    /** @return the line's engines at the last update, in position order */
    List<BlockPos> engines(Line line) {
        return known.get(line).engines;
    }

    /** @return the line's loads at the last update, in position order */
    List<BlockPos> loads(Line line) {
        return known.get(line).loads;
    }

    Lines graph() {
        return lines;
    }

    Gearing gearing(Line line) {
        return known.get(line).gearing;
    }

    long loadOf(BlockPos pos) {
        return loads.get(pos);
    }

    LineSpeed speedOf(Set<BlockPos> members) {
        Gearing gearing = Gearing.of(members, lines, parts);
        return choose(sorted(members, engines), sorted(members, loads), gearing);
    }

    /** @return whether the engine here turns the way its line does and is fast enough for it */
    public boolean helps(BlockPos pos) {
        Engine engine = engines.get(pos).engine;
        long speed = speedOf(pos) * engine.direction();
        return speed > 0 && speed <= engine.topSpeed() * LineSpeed.ONE_RPM;
    }

    /** @return whether there is an engine here that turns the other way than the strongest side of its line */
    public boolean isAgainst(BlockPos pos) {
        Drive drive = engines.get(pos);
        Known state = known.get(lines.lineAt(pos));
        if (drive == null || state == null || state.speed == null || state.gearing.problem() != null) {
            return false;
        }
        int sign = state.gearing.turns().get(pos).sign();
        return drive.engine.direction() * sign * state.speed.direction() < 0;
    }

    /** @return whether there is an engine here that its line outruns */
    public boolean isTooSlow(BlockPos pos) {
        return engines.containsKey(pos) && speedOf(pos) != 0 && !isAgainst(pos) && !helps(pos);
    }

    /** @return how the line turned at the last update */
    public LineSpeed speed(Line line) {
        return known.get(line).speed;
    }

    /** @return how fast the part here turns, in units of {@link LineSpeed#ONE_RPM}; negative is the other way */
    public long speedOf(BlockPos pos) {
        Known state = known.get(lines.lineAt(pos));
        if (state == null || state.speed == null || state.speed.speed() == 0 || state.pausedBy != null) {
            return 0;
        }
        Turn turn = state.gearing.turns().get(pos);
        return (state.speed.speed() << turn.doublings()) * turn.sign() * state.speed.direction();
    }

    private static List<BlockPos> sorted(Line line, Map<BlockPos, ?> of) {
        return sorted(line.members(), of);
    }

    private static List<BlockPos> sorted(Set<BlockPos> members, Map<BlockPos, ?> of) {
        return members.stream().filter(of::containsKey).sorted().toList();
    }

    private LineSpeed choose(Known state) {
        return choose(state.engines, state.loads, state.gearing);
    }

    private LineSpeed choose(List<BlockPos> lineEngines, List<BlockPos> lineLoads, Gearing gearing) {
        if (gearing.problem() != null) {
            return gearing.problem();
        }
        Map<BlockPos, Turn> turns = gearing.turns();
        List<Pull> pulls = lineEngines.stream()
                .map(pos -> pull(pos, engines.get(pos), turns.get(pos)))
                .toList();
        long load = lineLoads.stream()
                .mapToLong(pos -> loads.get(pos) << turns.get(pos).doublings())
                .sum();
        BlockPos fastest = gearing.fastest();
        return new SpeedChoice(pulls, load, fastest, turns.get(fastest).doublings()).choose();
    }

    /** One turn of the slowest part is several turns of a faster one, so its force counts that often. */
    private static Pull pull(BlockPos pos, Drive drive, Turn turn) {
        return new Pull(
                pos,
                drive.engine.direction() * turn.sign(),
                drive.engine.ratedForce() << turn.doublings(),
                drive.force << turn.doublings(),
                drive.engine.topSpeed() * LineSpeed.ONE_RPM >> turn.doublings());
    }

    private void changed(BlockPos pos) {
        Known state = known.get(lines.lineAt(pos));
        if (state != null) {
            state.speed = null;
            state.pausedBy = null;
        }
    }

    private void requirePart(BlockPos pos) {
        if (!parts.containsKey(pos)) {
            throw new DomainException("There is no part at " + pos);
        }
    }
}
