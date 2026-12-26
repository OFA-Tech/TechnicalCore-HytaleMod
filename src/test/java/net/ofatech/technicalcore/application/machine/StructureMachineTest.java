package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.signal.Run;
import net.ofatech.technicalcore.domain.signal.Signal;
import net.ofatech.technicalcore.domain.signal.SignalType;
import net.ofatech.technicalcore.domain.structure.Check;
import net.ofatech.technicalcore.domain.structure.Ground;
import net.ofatech.technicalcore.domain.structure.Offset;
import net.ofatech.technicalcore.domain.structure.Part;
import net.ofatech.technicalcore.domain.structure.Pattern;
import net.ofatech.technicalcore.domain.structure.Shape;
import net.ofatech.technicalcore.domain.structure.Site;
import net.ofatech.technicalcore.domain.structure.Wrong;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** A machine of many blocks. It faces east, so its casing stands at the west of it. */
class StructureMachineTest {

    private static final BlockPos MAIN = new BlockPos(0, 0, 0);
    private static final BlockPos CASING = new BlockPos(-1, 0, 0);
    private static final BlockPos OTHER = new BlockPos(-2, 0, 0);

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final World world = new World();
    private PlacedBlocks<String> blocks = grid();

    StructureMachineTest() {
        lists.sources()
                .add(
                        "test",
                        "test:source",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 1_000).rule(view -> Share.FULL));
        lists.lines().add("test", "test:cable", 0, () -> LineType.of(PowerKind.ELECTRICITY, 1_000, 10_000));
        lists.machines()
                .add(
                        "test",
                        "test:press",
                        0,
                        () -> MachineType.of("Kiln", List.of(MachineType.Tier.of(10_000, 500, Map.of())), 0)
                                .shape(new Pattern(List.of(new Part(new Offset(0, 0, 1), Set.of("casing"))))));
        lists.recipes()
                .add(
                        "test",
                        "test:bake",
                        0,
                        () -> RecipeType.of(
                                "Kiln",
                                1_000,
                                List.of(new RecipeType.Ingredient("dirt", 1)),
                                List.of(new RecipeType.Result("bar", 1, 1_000))));
        power();
    }

    @Test
    void anUnfinishedStructureTakesNoPowerAndKeepsItsItems() {
        Host host = press(MAIN, Face.EAST);

        run(5_000);

        assertThat(readout(MAIN).reason()).isEqualTo("technicalcore.structure.incomplete");
        assertThat(readout(MAIN).energy()).isZero();
        assertThat(host.inputs).containsExactly("dirt");
        assertThat(readout(MAIN).wrong())
                .containsExactly(new Wrong(CASING, new Offset(0, 0, 1), Set.of("casing"), Wrong.Why.BLOCK));

        world.blocks.put(CASING, "casing");
        world.changes++;
        run(5_000);

        assertThat(readout(MAIN).wrong()).isEmpty();
        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aBrokenPartPausesTheJobAndItGoesOnWhenThePartIsBack() {
        world.blocks.put(CASING, "casing");
        world.changes++;
        Host host = press(MAIN, Face.EAST);
        run(1_000);
        long paid = readout(MAIN).paidJoules();
        assertThat(paid).isPositive();

        world.blocks.remove(CASING);
        world.changes++;
        run(1_000);
        Readout stopped = readout(MAIN);
        run(20_000);

        assertThat(readout(MAIN).paidJoules()).isEqualTo(stopped.paidJoules());
        assertThat(readout(MAIN).energy()).isEqualTo(stopped.energy());
        assertThat(host.outputs).isEmpty();

        world.blocks.put(CASING, "casing");
        world.changes++;
        run(5_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aMachineStoppedByASignalChecksItsStructureBeforeItStartsAgain() {
        world.blocks.put(CASING, "casing");
        Host host = press(MAIN, Face.EAST);
        blocks.own(MAIN, PlayerId.of(new UUID(1, 2)));
        lists.signals().add("test", "test:switch", 0, SignalType::of);
        blocks.load(new BlockPos(0, 0, -3), BlockKind.SIGNAL, "test:switch", null, Face.NORTH, new Host());
        assertThat(blocks.link(MAIN, new BlockPos(0, 0, -3), PlayerId.of(new UUID(1, 2))))
                .isTrue();
        blocks.setRun(MAIN, Run.WITH_SIGNAL);
        world.signal = Signal.OFF;
        world.switchChanges++;
        run(3_000);
        long paid = readout(MAIN).paidJoules();

        // No count near the structure shows that the casing is gone.
        world.blocks.remove(CASING);
        world.signal = Signal.ON;
        world.switchChanges++;
        run(100);

        assertThat(readout(MAIN).paidJoules()).isEqualTo(paid);
        assertThat(host.outputs).isEmpty();
    }

    @Test
    void nothingIsPaidFromTheStepInWhichAPartIsGone() {
        world.blocks.put(CASING, "casing");
        press(MAIN, Face.EAST);
        run(1_500);
        long paid = readout(MAIN).paidJoules();
        assertThat(paid).isPositive();

        world.blocks.remove(CASING);
        world.changes++;
        run(50);

        assertThat(readout(MAIN).paidJoules()).isEqualTo(paid);
    }

    @Test
    void aLoadedMachineIsCheckedBeforeItWorks() {
        world.blocks.put(CASING, "casing");
        Host host = press(MAIN, Face.EAST);
        run(1_500);
        long paid = readout(MAIN).paidJoules();
        SavedData saved = blocks.unload(MAIN);
        // Elsewhere, so that its first turn does not come by chance in the first step. It has no casing there.
        BlockPos there = new BlockPos(7, 3, 9);

        blocks.load(there, BlockKind.MACHINE, "test:press", saved, Face.EAST, host);
        assertThat(readout(there).energy()).isPositive();
        run(50);

        assertThat(readout(there).paidJoules()).isEqualTo(paid);
        assertThat(readout(there).reason()).isEqualTo("technicalcore.structure.incomplete");
    }

    @Test
    void aPlaceThatCannotBeReadPausesAndLosesNothing() {
        world.blocks.put(CASING, "casing");
        world.changes++;
        Host host = press(MAIN, Face.EAST);
        run(1_000);
        world.unread.add(CASING);
        world.changes++;
        run(1_000);
        Readout stopped = readout(MAIN);

        run(20_000);

        assertThat(readout(MAIN).reason()).isEqualTo("technicalcore.structure.unknown");
        assertThat(readout(MAIN).paidJoules()).isEqualTo(stopped.paidJoules());
        assertThat(host.outputs).isEmpty();

        world.unread.clear();
        world.changes++;
        run(5_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void theOlderOfTwoStructuresKeepsASharedBlockAlsoWhenItLoadsLast() {
        world.blocks.put(CASING, "casing");
        Host first = press(MAIN, Face.EAST);
        run(100);
        press(OTHER, Face.WEST);
        run(2_000);
        assertThat(readout(OTHER).reason()).isEqualTo("technicalcore.structure.incomplete");

        SavedData older = blocks.unload(MAIN);
        assertThat(older.version()).isEqualTo(10);
        assertThat(older.values()).containsKey("Completed");
        run(1_100);
        // Nobody knows the claim of a block that is not loaded.
        assertThat(readout(OTHER).reason()).isEmpty();
        run(500);
        long paid = readout(OTHER).paidJoules();
        assertThat(paid).isPositive();

        blocks.load(MAIN, BlockKind.MACHINE, "test:press", older, Face.EAST, first);
        run(1_100);

        assertThat(readout(MAIN).reason()).isEmpty();
        assertThat(readout(OTHER).reason()).isEqualTo("technicalcore.structure.incomplete");
        assertThat(readout(OTHER).paidJoules()).isGreaterThanOrEqualTo(paid);
    }

    /** The claim at the older main block cannot be read, or the block both share has unloaded. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void theOlderKeepsItsTimeAndTheSharedBlockThroughATimeWhenNothingCanBeTold(boolean claims) {
        world.blocks.put(CASING, "casing");
        Host first = press(MAIN, Face.EAST);
        run(100);
        press(OTHER, Face.WEST);
        run(1_500);
        SavedData older = blocks.unload(MAIN);
        blocks.load(MAIN, BlockKind.MACHINE, "test:press", older, Face.EAST, first);
        run(1_500);

        (claims ? world.unclaimable : world.unread).add(claims ? MAIN : CASING);
        world.changes++;
        run(3_000);
        assertThat(readout(MAIN).reason()).isEqualTo("technicalcore.structure.unknown");
        assertThat(readout(OTHER).reason()).isNotEmpty();
        world.unclaimable.clear();
        world.unread.clear();
        world.changes++;
        run(3_000);

        assertThat(readout(MAIN).reason()).isEmpty();
        assertThat(readout(OTHER).reason()).isEqualTo("technicalcore.structure.incomplete");
        assertThat(blocks.unload(MAIN).values().get("Completed"))
                .isEqualTo(older.values().get("Completed"));
    }

    @Test
    void aChangeThatNoCountShowsIsFoundByTheSafetyNet() {
        press(MAIN, Face.EAST);
        run(2_000);

        world.blocks.put(CASING, "casing");
        run(10_050);

        assertThat(readout(MAIN).reason()).isEmpty();
    }

    @Test
    void aChangedClaimIsLookedAtWithinASecond() {
        world.blocks.put(CASING, "casing");
        world.unclaimable.add(MAIN);
        press(MAIN, Face.EAST);
        run(2_000);

        world.unclaimable.clear();
        world.claimChanges++;
        run(1_050);

        assertThat(readout(MAIN).reason()).isEmpty();
    }

    @Test
    void aClaimChangeDoesNotMakeEveryWorkingStructureCheckInTheSameStep() {
        world.blocks.put(CASING, "casing");
        // This place's turn comes 78 ms after a change that all see.
        Host host = press(OTHER, Face.WEST);
        // Enough to stay at work: a sleeping one is spread by its own turn.
        host.inputs.addAll(Collections.nCopies(20, "dirt"));
        run(3_000);
        world.reads = 0;

        world.claimChanges++;
        run(50);
        assertThat(world.reads).isZero();
        run(100);

        assertThat(world.reads).isPositive();
    }

    @Test
    void aBurstOfChangesCostsOneCheck() {
        press(MAIN, Face.EAST);
        run(3_000);
        world.reads = 0;
        world.changes++;
        run(1_000);
        int one = world.reads;
        assertThat(one).isPositive();
        world.reads = 0;

        for (int i = 0; i < 20; i++) {
            world.changes++;
            run(50);
        }

        assertThat(world.reads).isEqualTo(one);
    }

    @Test
    void aSleepingMachineIsCheckedFullyBeforeItWorksAgain() {
        world.blocks.put(CASING, "casing");
        Host host = press(MAIN, Face.EAST);
        run(5_000);
        assertThat(host.outputs).containsExactly("bar");

        world.blocks.remove(CASING);
        host.inputs.add("dirt");
        run(100);

        assertThat(readout(MAIN).reason()).isEqualTo("technicalcore.structure.incomplete");
        assertThat(host.inputs).containsExactly("dirt");
    }

    @Test
    void anotherModsCheckSeesTakenPlacesAndTakesNone() {
        world.blocks.put(CASING, "casing");
        Shape shape = new Pattern(List.of(new Part(new Offset(0, 0, 1), Set.of("casing"))));
        assertThat(blocks.check(shape, OTHER, Face.WEST, null, world).state()).isEqualTo(Check.State.COMPLETE);

        press(MAIN, Face.EAST);
        run(2_000);

        assertThat(readout(MAIN).reason()).isEmpty();
        assertThat(blocks.check(shape, OTHER, Face.WEST, null, world).wrong())
                .extracting(Wrong::why)
                .containsExactly(Wrong.Why.TAKEN);
        assertThat(blocks.check(shape, MAIN, Face.EAST, null, world).state()).isEqualTo(Check.State.COMPLETE);
    }

    @Test
    void withoutAWorldToReadNothingIsDecided() {
        Host host = new Host();
        host.world = null;
        load(MAIN, Face.EAST, host);

        run(2_000);

        assertThat(readout(MAIN).reason()).isEqualTo("technicalcore.structure.unknown");
    }

    private PlacedBlocks<String> grid() {
        return new PlacedBlocks<>("world", "", lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log);
    }

    /** A source and cables behind both places a machine can stand. */
    private void power() {
        blocks.load(new BlockPos(0, 0, 2), BlockKind.SOURCE, "test:source", null, Face.UP, new Host());
        for (BlockPos at : List.of(new BlockPos(0, 0, 1), new BlockPos(-1, 0, 1), new BlockPos(-2, 0, 1))) {
            blocks.load(at, BlockKind.LINE, "test:cable", null, Face.UP, new Host());
        }
    }

    private Host press(BlockPos at, Face facing) {
        Host host = new Host();
        load(at, facing, host);
        return host;
    }

    private void load(BlockPos at, Face facing, Host host) {
        host.inputs.add("dirt");
        blocks.load(at, BlockKind.MACHINE, "test:press", null, facing, host);
    }

    private Readout readout(BlockPos at) {
        return blocks.readout(at).orElseThrow();
    }

    private void run(int millis) {
        for (int i = 0; i < millis / 50; i++) {
            blocks.step(50);
        }
    }

    private final class Host extends PlacedBlocksTest.Host {
        private Ground world = StructureMachineTest.this.world;

        @Override
        public Ground ground() {
            return world;
        }
    }

    private static final class World implements Ground {
        private final Map<BlockPos, String> blocks = new HashMap<>();
        private final Set<BlockPos> unread = new HashSet<>();
        private final Set<BlockPos> unclaimable = new HashSet<>();
        private long changes;
        private long switchChanges;
        private long claimChanges;
        private int reads;
        private Signal signal = Signal.ON;

        @Override
        public long changes(BlockPos at) {
            return at.z() == -3 ? switchChanges : changes;
        }

        @Override
        public Signal signal(BlockPos at) {
            return signal;
        }

        @Override
        public long claimChanges() {
            return claimChanges;
        }

        @Override
        public Site.Cell cell(BlockPos at) {
            reads++;
            return unread.contains(at) ? null : new Site.Cell(blocks.getOrDefault(at, Pattern.AIR), at, Set.of(at));
        }

        @Override
        public Site.Land land(PlayerId owner, BlockPos at) {
            return unclaimable.contains(at) ? Site.Land.UNKNOWN : Site.Land.ALLOWED;
        }

        @Override
        public Site.Land use(PlayerId player, BlockPos at) {
            return Site.Land.ALLOWED;
        }
    }
}
