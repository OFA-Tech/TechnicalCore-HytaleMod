package net.ofatech.technicalcore.domain.energy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import net.ofatech.technicalcore.domain.energy.LineLoad.Battery;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.line.Line;
import org.junit.jupiter.api.Test;

/** Plays random building, cutting, unloading and power use, and checks every joule after every step. */
class EnergyLinesRandomTest {

    private static final int SEEDS = 300;
    private static final int STEPS = 400;
    private static final int SIZE = 5;
    private static final int AREA = 2;

    @Test
    void noJouleAppearsOrVanishes() {
        for (long seed = 1; seed <= SEEDS; seed++) {
            play(seed, false);
        }
    }

    @Test
    void noHeatAppearsOrVanishes() {
        for (long seed = 1; seed <= SEEDS; seed++) {
            play(seed, true);
        }
    }

    /** To repeat a failure, call this with the seed from the message. */
    private static void play(long seed, boolean heat) {
        Game game = new Game(new Random(seed), heat);
        for (int step = 1; step <= STEPS; step++) {
            try {
                game.act();
                game.check();
            } catch (RuntimeException | AssertionError e) {
                throw new AssertionError("seed " + seed + ", step " + step + ", after: " + game.done, e);
            }
        }
    }

    private record Unloaded(Cable cable, Set<Face> faces, long share) {}

    private static final class Game {
        private final Random random;
        private final boolean heat;
        private final EnergyLines lines;
        private final Map<BlockPos, Cable> cables = new TreeMap<>();
        private final Map<BlockPos, Set<Face>> faces = new HashMap<>();
        private final Map<BlockPos, Unloaded> unloaded = new TreeMap<>();
        private String done = "";
        private long expected;

        Game(Random random, boolean heat) {
            this.random = random;
            this.heat = heat;
            lines = new EnergyLines(heat);
        }

        /** Joules per unit of capacity that the hottest pipe had at most, loaded or not. */
        private double hottest;

        void act() {
            done = "";
            int changes = 1 + random.nextInt(4);
            for (int i = 0; i < changes; i++) {
                done += change() + "; ";
                assertThat(lines.total()).as("total before the update").isEqualTo(expected);
            }
            if (heat) {
                lines.update();
                assertNotHotter();
            }
            if (random.nextBoolean()) {
                done += "power step";
                lines.step(Step.first(1 + random.nextInt(200)), new RandomPorts());
            } else {
                lines.update();
            }
            if (heat) {
                lines.update();
                // A source may heat the line, so this is the new mark.
                hottest = hottestNow();
            }
        }

        private void assertNotHotter() {
            for (Line line : lines.all()) {
                LineStatus status = lines.status(line);
                // Whole joules can put one more on a pipe than its part.
                assertThat((double) (status.stored() - line.members().size()) / status.capacity())
                        .as("heat of the line with %s", line.members())
                        .isLessThanOrEqualTo(hottest);
            }
        }

        private double hottestNow() {
            double most = 0;
            for (Line line : lines.all()) {
                LineStatus status = lines.status(line);
                most = Math.max(most, (double) status.stored() / status.capacity());
            }
            for (Unloaded saved : unloaded.values()) {
                most = Math.max(most, (double) saved.share() / saved.cable().capacity());
            }
            return most;
        }

        private String change() {
            return switch (random.nextInt(10)) {
                case 0, 1, 2, 3 -> place();
                case 4, 5 -> cut();
                case 6 -> unloadArea();
                case 7, 8 -> loadArea();
                default -> turnFaces();
            };
        }

        private String place() {
            BlockPos pos = new BlockPos(random.nextInt(SIZE), random.nextInt(SIZE), random.nextInt(SIZE));
            if (cables.containsKey(pos) || unloaded.containsKey(pos)) {
                return "nothing";
            }
            Cable cable = new Cable(1 + random.nextInt(1_000), 1 + random.nextInt(50_000));
            long share = random.nextInt(1_500);
            put(pos, cable, randomFaces(), share);
            hottest = Math.max(hottest, (double) share / cable.capacity());
            expected += share;
            return "place " + pos;
        }

        private String cut() {
            BlockPos pos = anyCable();
            if (pos == null) {
                return "nothing";
            }
            boolean alone = neighbours(pos).isEmpty();
            long lost = lines.breakCable(pos);
            if (!alone && !heat) {
                assertThat(lost).as("energy lost although a cable was left").isZero();
            }
            expected -= lost;
            cables.remove(pos);
            faces.remove(pos);
            return "break " + pos;
        }

        private String unloadArea() {
            int areaX = random.nextInt(SIZE) / AREA;
            int areaZ = random.nextInt(SIZE) / AREA;
            for (BlockPos pos : List.copyOf(cables.keySet())) {
                if (pos.x() / AREA == areaX && pos.z() / AREA == areaZ) {
                    long share = lines.unload(pos);
                    assertThat(share).as("share of %s", pos).isNotNegative();
                    expected -= share;
                    unloaded.put(pos, new Unloaded(cables.remove(pos), faces.remove(pos), share));
                }
            }
            return "unload area " + areaX + "," + areaZ;
        }

        private String loadArea() {
            if (unloaded.isEmpty()) {
                return "nothing";
            }
            BlockPos any = List.copyOf(unloaded.keySet()).get(random.nextInt(unloaded.size()));
            for (BlockPos pos : List.copyOf(unloaded.keySet())) {
                if (pos.x() / AREA == any.x() / AREA && pos.z() / AREA == any.z() / AREA) {
                    Unloaded saved = unloaded.remove(pos);
                    put(pos, saved.cable(), saved.faces(), saved.share());
                    expected += saved.share();
                }
            }
            return "load area of " + any;
        }

        private String turnFaces() {
            BlockPos pos = anyCable();
            if (pos == null) {
                return "nothing";
            }
            Set<Face> open = randomFaces();
            lines.setFaces(pos, open);
            faces.put(pos, open);
            return "faces of " + pos + " " + open;
        }

        private void put(BlockPos pos, Cable cable, Set<Face> open, long share) {
            lines.add(pos, cable, open, share);
            cables.put(pos, cable);
            faces.put(pos, open);
        }

        private BlockPos anyCable() {
            return cables.isEmpty() ? null : List.copyOf(cables.keySet()).get(random.nextInt(cables.size()));
        }

        private Set<Face> randomFaces() {
            Set<Face> open = EnumSet.allOf(Face.class);
            open.removeIf(face -> random.nextInt(6) == 0);
            return open;
        }

        void check() {
            assertThat(lines.total()).as("total energy").isEqualTo(expected);
            Set<BlockPos> seen = new HashSet<>();
            int pieces = 0;
            for (BlockPos start : cables.keySet()) {
                if (seen.contains(start)) {
                    continue;
                }
                pieces++;
                Set<BlockPos> piece = flood(start);
                seen.addAll(piece);
                Line line = lines.lineAt(start);
                assertThat(line.members()).as("line at %s", start).containsExactlyInAnyOrderElementsOf(piece);
                LineStatus status = lines.status(line);
                assertThat(status.capacity())
                        .as("capacity at %s", start)
                        .isEqualTo(piece.stream()
                                .mapToLong(pos -> cables.get(pos).capacity())
                                .sum());
                assertThat(status.watts())
                        .as("limit at %s", start)
                        .isEqualTo(piece.stream()
                                .mapToLong(pos -> cables.get(pos).watts())
                                .min()
                                .orElseThrow());
                if (random.nextInt(4) == 0) {
                    assertThat(piece.stream().mapToLong(lines::share).sum())
                            .as("sum of the shares at %s", start)
                            .isEqualTo(status.stored());
                }
            }
            assertThat(lines.all()).as("number of lines").hasSize(pieces);
        }

        private Set<BlockPos> flood(BlockPos start) {
            Set<BlockPos> found = new HashSet<>(Set.of(start));
            Deque<BlockPos> open = new ArrayDeque<>(found);
            while (!open.isEmpty()) {
                for (BlockPos next : neighbours(open.pop())) {
                    if (found.add(next)) {
                        open.push(next);
                    }
                }
            }
            return found;
        }

        private List<BlockPos> neighbours(BlockPos pos) {
            List<BlockPos> result = new ArrayList<>();
            for (Face face : faces.get(pos)) {
                BlockPos next = pos.next(face);
                if (cables.containsKey(next) && faces.get(next).contains(face.opposite())) {
                    result.add(next);
                }
            }
            return result;
        }

        private final class RandomPorts implements EnergyLines.Ports {
            @Override
            public Load load(Line line) {
                if (random.nextInt(20) == 0) {
                    throw new IllegalStateException("a machine failed on purpose");
                }
                if (heat) {
                    HeatLoad load = new HeatLoad(sides(), sides());
                    long loss = random.nextInt(50);
                    return (stored, perDegree, limit) -> load.plan(stored, perDegree, loss, limit);
                }
                List<Battery> batteries = new ArrayList<>();
                for (int i = random.nextInt(3); i > 0; i--) {
                    long capacity = random.nextInt(5_000);
                    batteries.add(new Battery(random.nextInt((int) capacity + 1), capacity, random.nextInt(500)));
                }
                return new LineLoad(amounts(), amounts(), batteries);
            }

            private List<HeatLoad.Side> sides() {
                return amounts().stream()
                        .map(joules -> new HeatLoad.Side(joules, 20 + random.nextInt(5)))
                        .toList();
            }

            private List<Long> amounts() {
                return random.longs(random.nextInt(4), 0, 700).boxed().toList();
            }

            @Override
            public void apply(Line line, LineFlow flow) {
                expected += sum(flow.taken()) - sum(flow.delivered()) - sum(flow.batteryChanges()) - flow.lost();
            }

            private long sum(List<Long> amounts) {
                return amounts.stream().mapToLong(Long::longValue).sum();
            }
        }
    }
}
