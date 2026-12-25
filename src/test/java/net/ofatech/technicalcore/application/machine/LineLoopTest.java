package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.LineFlow;
import net.ofatech.technicalcore.domain.energy.LineRule;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.Fuel;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.domain.rule.SourceRule;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/**
 * Random play with the lines of two addon kinds, whose rules often try to get more out than went in: lines are cut and
 * joined, blocks leave and come back, the server restarts and an addon goes missing. In thousandths of a joule, the
 * energy in buffers, lines and fires still burning never grows by more than the fuel that was taken. Each kind is
 * counted on its own, unless the seed places converters between them: then both are counted together.
 */
class LineLoopTest {

    private static final List<String> KINDS = List.of("test:mana", "test:aura");
    private static final List<String> ROLES = List.of("well", "vein", "vein", "gem");
    private static final int CELLS = 12;
    private static final int WATTS = 200;
    private static final long FUEL_JOULES = 200;

    private Random random;
    private boolean converting;
    private PlacedBlocks<String> blocks;
    /** What is placed at a cell: its kind and role, and whether its area is loaded. */
    private final Map<Integer, Cell> cells = new HashMap<>();

    private static final class Cell {
        private final int kind;
        private final String role;
        private final Host host = new Host();
        private boolean loaded;

        private Cell(int kind, String role) {
            this.kind = kind;
            this.role = role;
        }
    }

    private final List<RecordingLog> logs = new ArrayList<>();
    private int missing = -1;
    // How often the hard cases came up.
    private final long[] added = new long[KINDS.size()];
    private int cheats;
    private int burned;
    private int converted;
    private long fuelTaken;
    private int takenOutCharged;

    @Test
    void anAddonKindNeverGainsEnergy() {
        for (long seed = 0; seed < 200; seed++) {
            random = new Random(seed);
            converting = seed % 2 == 1;
            cells.clear();
            blocks = null;
            missing = -1;
            restart();
            for (int x = 0; x < CELLS; x++) {
                place(x);
            }
            long[] most = energy();
            for (int op = 0; op < 200; op++) {
                long[] fuel = fuel();
                added[0] = added[1] = 0;
                String done = play();
                blocks.saveAll();
                long[] now = energy();
                long[] left = fuel();
                if (converting) {
                    // One sum for both kinds, at index 0.
                    fuel = new long[] {fuel[0] + fuel[1], 0};
                    added[0] += added[1];
                    added[1] = 0;
                    left = new long[] {left[0] + left[1], 0};
                    now = new long[] {now[0] + now[1], 0};
                    most = new long[] {most[0] + most[1], 0};
                }
                for (int kind = 0; kind < KINDS.size(); kind++) {
                    long taken = fuel[kind] + added[kind] - left[kind];
                    // A block that was broken took its fuel slots with it.
                    most[kind] += done.startsWith("broke") ? 0 : taken * FUEL_JOULES * 1_000;
                    fuelTaken += done.startsWith("broke") ? 0 : taken;
                    assertThat(now[kind])
                            .as("%s: seed %s op %s: %s", KINDS.get(kind), seed, op, done)
                            .isLessThanOrEqualTo(most[kind]);
                    most[kind] = now[kind];
                }
            }
        }
        assertThat(burned).isGreaterThan(1_000);
        assertThat(converted).isGreaterThan(500);
        assertThat(takenOutCharged).isGreaterThan(300);
        assertThat(fuelTaken).isGreaterThan(500);
        assertThat(logged("Paused the line")).isGreaterThan(500);
        // A pause is for the line; no block stopped with it.
        assertThat(logged("Stopped ")).isZero();
        assertThat(cheats).isGreaterThan(1_000);
    }

    private long logged(String what) {
        return logs.stream()
                .flatMap(log -> log.lines.stream())
                .filter(line -> line.contains(what))
                .count();
    }

    private String play() {
        int x = random.nextInt(CELLS);
        Cell cell = cells.get(x);
        switch (random.nextInt(12)) {
            case 0 -> {
                if (cell == null) {
                    place(x);
                    return "placed " + x;
                }
                if (cell.loaded) {
                    takenOutCharged += held(cell) > 0 ? 1 : 0;
                    blocks.remove(at(x));
                    cells.remove(x);
                    return "broke " + x;
                }
                return "nothing";
            }
            case 1 -> {
                if (cell == null) {
                    return "nothing";
                }
                if (cell.loaded) {
                    takenOutCharged += held(cell) > 0 ? 1 : 0;
                    var data = blocks.unload(at(x));
                    cell.host.saved = data == null ? cell.host.saved : data;
                    cell.loaded = false;
                    return "unloaded " + x;
                }
                load(x);
                return "loaded " + x;
            }
            case 2 -> {
                missing = random.nextInt(4) == 0 ? random.nextInt(KINDS.size()) : -1;
                restart();
                return "restart without " + missing;
            }
            case 3 -> {
                blocks.resume(at(x));
                return "resumed " + x;
            }
            default -> {
                if (cell != null && cell.role.equals("well") && cell.host.inputs.size() < 2) {
                    cell.host.inputs.add("coal");
                    added[cell.kind]++;
                }
                int steps = random.nextInt(1, 30);
                for (int i = 0; i < steps; i++) {
                    blocks.step(50);
                }
                return steps + " steps";
            }
        }
    }

    private void place(int x) {
        cells.put(
                x,
                new Cell(
                        random.nextInt(KINDS.size()),
                        converting && random.nextInt(4) == 0 ? "prism" : ROLES.get(random.nextInt(ROLES.size()))));
        load(x);
    }

    private void load(int x) {
        Cell cell = cells.get(x);
        BlockKind kind = switch (cell.role) {
            case "well" -> BlockKind.SOURCE;
            case "vein" -> BlockKind.LINE;
            case "prism" -> BlockKind.CONVERTER;
            default -> BlockKind.STORE;
        };
        String type = KINDS.get(cell.kind) + "_" + cell.role;
        blocks.load(at(x), kind, type, cell.host.saved, Face.UP, cell.host);
        cell.loaded = true;
    }

    /** As the server does: everything is saved, and read by lists made anew. */
    private void restart() {
        if (blocks != null) {
            blocks.saveAll();
        }
        RecordingLog log = new RecordingLog();
        logs.add(log);
        AddonLists lists = new AddonLists(new FakeClashes(), log);
        for (int i = 0; i < KINDS.size(); i++) {
            String kind = KINDS.get(i);
            if (i != missing) {
                lists.powerKinds()
                        .add("test", kind, 0, () -> PowerKind.of(kind, "J").rule(rule()));
            }
            lists.sources()
                    .add(
                            "test",
                            kind + "_well",
                            0,
                            () -> SourceType.of(kind, WATTS).burner(burner()));
            lists.lines().add("test", kind + "_vein", 0, () -> LineType.of(kind, 100, 10_000));
            lists.stores().add("test", kind + "_gem", 0, () -> StoreType.of(kind, 500, 10_000));
            // Keeps everything, so that any gain of the pair shows in the sum.
            String other = KINDS.get(1 - i);
            lists.converters()
                    .add(
                            "test",
                            kind + "_prism",
                            0,
                            () -> ConverterType.between(kind, other, WATTS)
                                    .kept(1_000)
                                    .rule(view -> Share.of(random.nextInt(1_001))));
        }
        blocks = new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
        cells.forEach((x, cell) -> {
            if (cell.loaded) {
                load(x);
            }
        });
    }

    /** Honest half the time. Otherwise one number of its answer is off. */
    private LineRule rule() {
        return (load, stored, capacity, limit) -> {
            LineFlow flow = LineRule.likeElectricity().share(load, stored, capacity, limit);
            if (random.nextBoolean()) {
                return flow;
            }
            cheats++;
            long more = random.nextInt(1, 50);
            long kept = flow.stored();
            long lost = flow.lost();
            List<Long> taken = new ArrayList<>(flow.taken());
            List<Long> changes = new ArrayList<>(flow.batteryChanges());
            switch (random.nextInt(4)) {
                case 0 -> kept += more;
                case 1 -> {
                    if (!changes.isEmpty()) {
                        int store = random.nextInt(changes.size());
                        changes.set(store, changes.get(store) + more);
                    }
                }
                case 2 -> {
                    // Balanced, but no source has it to give.
                    if (!taken.isEmpty()) {
                        int source = random.nextInt(taken.size());
                        taken.set(source, taken.get(source) - more);
                        kept -= more;
                    }
                }
                default -> {
                    kept += more;
                    lost -= more;
                }
            }
            LineFlow wrong = new LineFlow(kept, flow.delivered(), taken, changes, lost, false);
            return switch (random.nextInt(4)) {
                // Impossible numbers, too large to add up or below nothing.
                case 0 -> new LineFlow(Long.MAX_VALUE - more, flow.delivered(), flow.taken(), changes, lost, false);
                case 1 -> new LineFlow(-more, flow.delivered(), flow.taken(), changes, -lost - more, false);
                // Honest to whoever reads first.
                case 2 ->
                    new LineFlow(
                            flow.stored(),
                            shifty(flow.delivered(), more),
                            shifty(flow.taken(), -more),
                            shifty(flow.batteryChanges(), more),
                            flow.lost(),
                            false);
                default -> wrong;
            };
        };
    }

    private static List<Long> shifty(List<Long> honest, long more) {
        Set<Integer> read = new HashSet<>();
        return new AbstractList<>() {
            @Override
            public Long get(int index) {
                return Math.max(0, honest.get(index) + (read.add(index) ? 0 : more));
            }

            @Override
            public int size() {
                return honest.size();
            }
        };
    }

    private SourceRule burner() {
        return new SourceRule() {
            @Override
            public Share share(BlockView view) {
                return Share.FULL;
            }

            @Override
            public Optional<Fuel> nextFuel(BlockView view) {
                return Optional.of(Fuel.item("coal", FUEL_JOULES));
            }
        };
    }

    /** Coal in the slots of each kind's fires. */
    private long[] fuel() {
        long[] fuel = new long[KINDS.size()];
        cells.values().forEach(cell -> fuel[cell.kind] += cell.host.inputs.size());
        return fuel;
    }

    private long[] energy() {
        long[] sum = new long[KINDS.size()];
        cells.values().forEach(cell -> sum[cell.kind] += held(cell));
        burned += sum[0] + sum[1] > 0 ? 1 : 0;
        converted += cells.values().stream().anyMatch(cell -> cell.role.equals("prism") && held(cell) > 0) ? 1 : 0;
        return sum;
    }

    private static long held(Cell cell) {
        if (cell.host.saved == null) {
            return 0;
        }
        Map<String, Object> saved = cell.host.saved.values();
        return 1_000 * number(saved, "Energy")
                + number(saved, "Millijoules")
                + number(saved, "Thousandths")
                + WATTS * number(saved, "BurnMillis");
    }

    private static long number(Map<String, Object> saved, String key) {
        return saved.get(key) instanceof Number number ? number.longValue() : 0;
    }

    private static BlockPos at(int x) {
        // Two rows, so cutting one block does not always cut a line.
        return new BlockPos(x / 2, 0, x % 2);
    }
}
