package net.ofatech.technicalcore.domain.pipe;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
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

    /** Why the set of a pulling face was not sent at its last try. */
    public enum Waiting {
        NONE,
        /** The source does not hold the whole set. */
        SHORT,
        /** No target takes all of it. */
        NO_ROOM,
        /** The pipe may not use the source, or any target. */
        REFUSED,
        /** The set was larger than the rate, which is catching up. */
        RESTING
    }

    /** @return why the set of this face waits; NONE also for a face without a set */
    public Waiting waitingAt(BlockPos pipe, Face face) {
        Pipe there = pipes.get(pipe);
        if (there == null) {
            return Waiting.NONE;
        }
        return there.pulls.stream()
                .filter(pull -> pull.port.face == face && pull.cargo.equals(ContentKind.ITEMS))
                .map(pull -> pull.restUntil > clock ? Waiting.RESTING : pull.waiting)
                .findFirst()
                .orElse(Waiting.NONE);
    }

    /** How many pairs of slot and target one try looks at, so that a huge storage room cannot slow down a step. */
    static final int LOOKS_PER_TRY = 64;

    /** How far the distances for nearest and furthest get in one step, for all pulls of the grid together. */
    static final int PIPES_WALKED_PER_STEP = 1_000;

    private static final int MILLIS_PER_TRY = 1_000;
    private static final int LONGEST_WAIT = 8_000;
    /** Pipes that load together start this far apart, so they do not all work in the same step. */
    private static final int MILLIS_APART = 50;

    private record Port(BlockPos pos, Face face, PipeFace setting) {
        private Filter filter() {
            return setting.filter();
        }
    }

    private static final class Pull {
        private final Port port;
        private final PipeType rate;
        /** A pipe of several kinds pulls each on its own. */
        private final String cargo;

        private long nextTry;
        /** After a set larger than the rate. Kept in memory only. */
        private long restUntil;

        private Waiting waiting = Waiting.NONE;
        private int wait = MILLIS_PER_TRY;
        /** Where the next look goes on: the slot, and how many of its targets were already tried. */
        private int slot;

        private int target;
        /** How many slots in a row had nothing that could move. */
        private int slotsDone;
        /**
         * For a fixed order: how many pipes away each pipe is, and each group of targets in that order. After a change
         * the old distances stay until the new ones are worked out.
         */
        private Map<BlockPos, Integer> distances;

        private boolean current;
        /** The distances being worked out, or null. */
        private Walk walk;
        /** The line changed during the walk, so another one has to follow. */
        private boolean changed;

        private final Map<Targets, List<Port>> ordered = new HashMap<>();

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

    private static final class Walk {
        private final Map<BlockPos, Integer> distances = new HashMap<>();
        private final Queue<BlockPos> next = new ArrayDeque<>();

        private Walk(BlockPos from) {
            distances.put(from, 0);
            next.add(from);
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

        /** The pushing faces that name entries, and the rest by priority, highest first. */
        private final List<Port> naming = new ArrayList<>();

        private final NavigableMap<Integer, Targets> others = new TreeMap<>(Comparator.reverseOrder());
        /** The groups of targets for an id, in the order they are served. Made when the id is first seen. */
        private final Map<String, List<Targets>> groups = new HashMap<>();

        private Throwable pausedBy;
    }

    private record Pipe(List<Pull> pulls, List<Port> pushes) {}

    private final Lines lines = new Lines();
    private final Map<BlockPos, Pipe> pipes = new HashMap<>();
    private final Map<Line, Known> known = new LinkedHashMap<>();
    private long clock;
    private int added;
    /** The pulls whose distances are due, the first one first. A change keeps their places. */
    private final Set<Pull> waiting = new LinkedHashSet<>();
    /** What each pipe is connected to, kept between walks: working it out is most of what a walk costs. */
    private final Map<BlockPos, List<BlockPos>> beside = new HashMap<>();
    /** Pipes walked for distances in the last step. */
    int walked;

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
            Port port = new Port(pos, face, setting);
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
        forgetAround(pos);
        pipes.put(pos, new Pipe(pulls, pushes));
    }

    public void remove(BlockPos pos) {
        Pipe gone = pipes.remove(pos);
        if (gone == null) {
            throw new DomainException("There is no pipe at " + pos);
        }
        gone.pulls.forEach(waiting::remove);
        Line line = lines.lineAt(pos);
        lines.remove(pos);
        forgetAround(pos);
        if (line != null) {
            known.put(line, new Known());
            if (line.members().isEmpty()) {
                known.remove(line);
            }
        }
    }

    private void forgetAround(BlockPos pos) {
        beside.remove(pos);
        for (Face face : Face.values()) {
            beside.remove(pos.next(face));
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
        walked = 0;
        update();
        List<Line> paused = new ArrayList<>();
        known.forEach((line, state) -> {
            if (state.pausedBy != null) {
                return;
            }
            try {
                for (Pull pull : state.pulls) {
                    if (clock >= pull.nextTry && clock >= pull.restUntil) {
                        attempt(state, pull, neighbours);
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                state.pausedBy = e;
                paused.add(line);
            }
        });
        walk();
        return paused;
    }

    private void walk() {
        while (walked < PIPES_WALKED_PER_STEP && !waiting.isEmpty()) {
            Pull pull = waiting.iterator().next();
            if (pull.walk == null) {
                pull.walk = new Walk(pull.port.pos);
            }
            Walk walk = pull.walk;
            while (walked < PIPES_WALKED_PER_STEP && !walk.next.isEmpty()) {
                BlockPos pos = walk.next.remove();
                walked++;
                if (lines.lineAt(pos) == null) {
                    // Removed since the walk found it.
                    continue;
                }
                for (BlockPos next : beside.computeIfAbsent(pos, lines::connected)) {
                    if (walk.distances.putIfAbsent(next, walk.distances.get(pos) + 1) == null) {
                        walk.next.add(next);
                    }
                }
            }
            if (walk.next.isEmpty()) {
                pull.distances = walk.distances;
                pull.walk = null;
                pull.current = !pull.changed;
                pull.changed = false;
                pull.ordered.clear();
                pull.target = 0;
                waiting.remove(pull);
            }
        }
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
                if (port.filter().names()) {
                    state.naming.add(port);
                } else {
                    state.others
                            .computeIfAbsent(port.setting.priority(), level -> new Targets())
                            .ports
                            .add(port);
                }
            }
        });
        // There may be a new target, so a long wait ends, but the pulls stay apart.
        for (Pull pull : state.pulls) {
            pull.wait = MILLIS_PER_TRY;
            if (pull.nextTry > clock) {
                pull.nextTry = clock + (pull.nextTry - clock) % MILLIS_PER_TRY;
            }
            pull.slotsDone = 0;
            pull.current = false;
            // A walk under way goes on: starting again, a line that changes often would never be done.
            pull.changed = pull.walk != null;
            pull.ordered.clear();
        }
    }

    /** By priority, and among equal ones the faces that name it before the others. */
    private static List<Targets> groups(Known line, String key, Predicate<String> matches) {
        return line.groups.computeIfAbsent(key, ignored -> {
            NavigableMap<Integer, Targets> named = new TreeMap<>(Comparator.reverseOrder());
            line.naming.stream()
                    .filter(port -> port.filter().accepts(matches))
                    .forEach(port -> named.computeIfAbsent(port.setting.priority(), level -> new Targets())
                            .ports
                            .add(port));
            NavigableSet<Integer> levels = new TreeSet<>(Comparator.reverseOrder());
            levels.addAll(named.keySet());
            levels.addAll(line.others.keySet());
            return levels.stream()
                    .flatMap(level -> Stream.of(named.get(level), line.others.get(level)))
                    .filter(Objects::nonNull)
                    .toList();
        });
    }

    /**
     * @return the group's targets, nearest or furthest first, equal ones by position, then side; empty while the
     *     distance to one of them is not known, and they take turns until then
     */
    private static List<Port> ordered(Pull pull, Targets group) {
        if (pull.port.setting.spread() == Spread.ROUND_ROBIN || pull.distances == null) {
            return List.of();
        }
        return pull.ordered.computeIfAbsent(group, ignored -> {
            if (!group.ports.stream().allMatch(port -> pull.distances.containsKey(port.pos))) {
                return List.of();
            }
            Comparator<Port> away = Comparator.comparing(port -> pull.distances.get(port.pos));
            if (pull.port.setting.spread() == Spread.FURTHEST) {
                away = away.reversed();
            }
            return group.ports.stream()
                    .sorted(away.thenComparing(Port::pos).thenComparing(Port::face))
                    .toList();
        });
    }

    /** @return how much of {@code most} the amounts of a face allow to move out of, or into, this block */
    private static long allowed(
            long most, Neighbours neighbours, Port port, Predicate<String> matches, Container block, boolean into) {
        long allowed = most;
        for (String entry : port.filter().ids()) {
            long amount = port.filter().amount(entry);
            if (amount > 0 && matches.test(entry)) {
                long upTo = into ? amount : amount + most;
                long there = guarded(neighbours, port, () -> block.count(entry, into, upTo), -1L);
                allowed = there < 0 ? 0 : Math.min(allowed, into ? amount - there : there - amount);
            }
        }
        return allowed;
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
        if (slots > 0 && pull.port.setting.spread() != Spread.ROUND_ROBIN && !pull.current) {
            waiting.add(pull);
            // Now, so that a short line has its order at once.
            walk();
        }
        if (pull.cargo.equals(ContentKind.ITEMS)
                && pull.port.filter().ids().stream()
                        .anyMatch(e -> pull.port.filter().setAmount(e) > 0)) {
            attemptSet(line, pull, neighbours, source, slots, find);
            return;
        }
        for (int looks = 0; looks < LOOKS_PER_TRY && left > 0 && pull.slotsDone < slots; looks++) {
            if (pull.slot >= slots) {
                pull.slot = 0;
                pull.target = 0;
            }
            int slot = pull.slot;
            String id = guarded(neighbours, pull.port, () -> source.offered(slot), null);
            // Ids are compared here; only a tag or a resource type needs the block that offers the item.
            Predicate<String> matches = entry -> entry.startsWith("#")
                    ? guarded(neighbours, pull.port, () -> source.offeredMatches(slot, entry), false)
                    : entry.equals(id);
            if (id == null || !pull.port.filter().accepts(matches)) {
                pull.nextSlot();
                continue;
            }
            long spare = allowed(left, neighbours, pull.port, matches, source, false);
            List<Targets> groups = groups(line, pull.cargo + " " + id, matches);
            int index = pull.target;
            int group = 0;
            while (group < groups.size() && index >= groups.get(group).ports.size()) {
                index -= groups.get(group++).ports.size();
            }
            if (spare <= 0 || group == groups.size()) {
                pull.nextSlot();
                continue;
            }
            Targets targets = groups.get(group);
            List<Port> fixed = ordered(pull, targets);
            boolean inTurn = fixed.isEmpty();
            Port port = inTurn ? targets.get(index) : fixed.get(index);
            pull.target++;
            if (!port.filter().accepts(matches)) {
                continue;
            }
            Optional<Container> target = found.computeIfAbsent(port, find);
            long moved = 0;
            if (target.isPresent()) {
                try {
                    long fits = allowed(spare, neighbours, port, matches, target.get(), true);
                    moved = fits <= 0 ? 0 : source.move(slot, fits, target.get());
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
                if (inTurn) {
                    targets.served(index);
                }
                pull.target = 0;
                pull.slotsDone = 0;
            }
        }
        plan(pull, left < most, slots);
    }

    /** The whole set of the pulling face to one target, or nothing. */
    private void attemptSet(
            Known line,
            Pull pull,
            Neighbours neighbours,
            Container source,
            int slots,
            Function<Port, Optional<Container>> find) {
        if (slots == 0) {
            retry(pull, source == null ? Waiting.REFUSED : Waiting.SHORT, true);
            return;
        }
        Filter filter = pull.port.filter();
        List<String> entries =
                filter.ids().stream().filter(e -> filter.setAmount(e) > 0).toList();
        long[] wanted = entries.stream().mapToLong(filter::setAmount).toArray();
        long total = Arrays.stream(wanted).sum();
        String[] ids = new String[slots];
        long[] held = new long[slots];
        for (int i = 0; i < slots; i++) {
            int slot = i;
            ids[slot] = guarded(neighbours, pull.port, () -> source.offered(slot), null);
            held[slot] = ids[slot] == null ? 0 : guarded(neighbours, pull.port, () -> source.held(slot), 0L);
        }
        BiPredicate<Integer, String> matches = (slot, entry) -> ids[slot] != null
                && (entry.startsWith("#")
                        ? guarded(neighbours, pull.port, () -> source.offeredMatches(slot, entry), false)
                        : entry.equals(ids[slot]));
        boolean[][] fits = new boolean[wanted.length][slots];
        List<Integer> candidates = new ArrayList<>();
        for (int slot = 0; slot < slots; slot++) {
            for (int entry = 0; entry < wanted.length; entry++) {
                fits[entry][slot] = matches.test(slot, entries.get(entry));
                if (fits[entry][slot] && !candidates.contains(slot)) {
                    candidates.add(slot);
                }
            }
        }
        Supplier<List<SetPick.Limit>> leave = () -> limits(neighbours, pull.port, source, false, total, slots, matches);
        if (SetPick.pick(wanted, held, fits, leave.get()) == null) {
            retry(pull, Waiting.SHORT, true);
            return;
        }
        String key = pull.cargo + " set "
                + candidates.stream().map(slot -> ids[slot]).distinct().sorted().toList();
        List<Targets> groups = groups(line, key, e -> candidates.stream().anyMatch(slot -> matches.test(slot, e)));
        boolean tried = false;
        boolean reached = false;
        for (int looks = 0; looks < LOOKS_PER_TRY; looks++) {
            int index = pull.target;
            int group = 0;
            while (group < groups.size() && index >= groups.get(group).ports.size()) {
                index -= groups.get(group++).ports.size();
            }
            if (group == groups.size()) {
                break;
            }
            Targets targets = groups.get(group);
            List<Port> fixed = ordered(pull, targets);
            Port port = fixed.isEmpty() ? targets.get(index) : fixed.get(index);
            pull.target++;
            tried = true;
            Optional<Container> target = find.apply(port);
            if (target.isEmpty()) {
                continue;
            }
            reached = true;
            long[] accepted = new long[slots];
            for (int i : candidates) {
                int slot = i;
                accepted[slot] = port.filter().accepts(e -> matches.test(slot, e)) ? held[slot] : 0;
            }
            try {
                List<SetPick.Limit> limits = leave.get();
                limits.addAll(limits(neighbours, port, target.get(), true, total, slots, matches));
                Map<Integer, Long> take = SetPick.pick(wanted, accepted, fits, limits);
                if (take != null && source.moveAll(take, target.get())) {
                    if (fixed.isEmpty()) {
                        targets.served(index);
                    }
                    long most = pull.rate.perSecond(pull.cargo);
                    if (total > most) {
                        pull.restUntil = clock + (total * MILLIS_PER_TRY + most - 1) / most;
                    }
                    pull.target = 0;
                    pull.waiting = Waiting.NONE;
                    plan(pull, true, slots);
                    return;
                }
            } catch (RuntimeException | LinkageError | StackOverflowError | AssertionError e) {
                if (!neighbours.failed(port.pos, port.face, e)
                        && !neighbours.failed(pull.port.pos, pull.port.face, e)) {
                    throw e;
                }
            }
        }
        boolean allTried =
                pull.target >= groups.stream().mapToInt(g -> g.ports.size()).sum();
        if (allTried) {
            pull.target = 0;
        }
        retry(pull, tried && !reached ? Waiting.REFUSED : Waiting.NO_ROOM, allTried);
    }

    /**
     * The amounts of a face as limits on the source slots: what a pull face leaves behind, or what a push face fills
     * its block up to.
     */
    private static List<SetPick.Limit> limits(
            Neighbours neighbours,
            Port port,
            Container block,
            boolean into,
            long most,
            int slots,
            BiPredicate<Integer, String> matches) {
        List<SetPick.Limit> limits = new ArrayList<>();
        for (String entry : port.filter().ids()) {
            if (port.filter().amount(entry) > 0) {
                long free = allowed(most, neighbours, port, entry::equals, block, into);
                boolean[] covered = new boolean[slots];
                for (int slot = 0; slot < slots; slot++) {
                    covered[slot] = matches.test(slot, entry);
                }
                limits.add(new SetPick.Limit(covered, free));
            }
        }
        return limits;
    }

    /** Waits, for longer each time once every target was looked at. */
    private void retry(Pull pull, Waiting why, boolean backOff) {
        pull.waiting = why;
        pull.slotsDone = 0;
        plan(pull, false, backOff ? 0 : 1);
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

    /** On the pull's own beat: a long step makes all pulls due at once, and they must not stay together. */
    private long after(long due, int wait) {
        long next = due + wait;
        return next > clock ? next : clock + Math.floorMod(next - clock - 1, MILLIS_PER_TRY) + 1;
    }

    private void plan(Pull pull, boolean moved, int slots) {
        if (moved) {
            // The next try starts at another slot, so one that is always full does not hold up the rest.
            pull.nextSlot();
            pull.slotsDone = 0;
            pull.wait = MILLIS_PER_TRY;
            pull.nextTry = after(pull.nextTry, MILLIS_PER_TRY);
        } else if (pull.slotsDone >= slots) {
            pull.slotsDone = 0;
            pull.nextTry = after(pull.nextTry, pull.wait);
            pull.wait = Math.min(2 * pull.wait, LONGEST_WAIT);
        } else {
            pull.nextTry = after(pull.nextTry, MILLIS_PER_TRY);
        }
    }
}
