package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.event.DomainEvent;
import net.ofatech.technicalcore.domain.event.LinePaused;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.Problem;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.Container;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.pipe.PipeUse;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** Pipes at x = 1 and 2. What they pull from is at 0, and what they push into is at 3. */
class PipeBlocksTest {

    private static final String PIPE = "test:pipe";
    private static final String BATTERY = "test:battery";
    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 2));
    private static final PlayerId STRANGER = PlayerId.of(new UUID(3, 4));
    private static final PipeFace PULL = PipeFace.of(FaceMode.PULL, Filter.NONE);
    private static final PipeFace PUSH = PipeFace.of(FaceMode.PUSH, Filter.NONE);

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(
            new FakeClashes(), log, id -> java.util.Optional.ofNullable(id.equals("test:oil") ? 2.0 : null));
    private final DomainEventBus bus = new DomainEventBus(log);
    private final List<DomainEvent> events = new ArrayList<>();
    private final Chest source = new Chest();
    private final Chest target = new Chest();
    /** Where the source is, if it is our own block. */
    private BlockPos ownSource;

    private PlacedBlocks<String> blocks = fresh();

    PipeBlocksTest() {
        bus.subscribe(DomainEvent.class, events::add);
        lists.pipes()
                .add(
                        "test",
                        PIPE,
                        0,
                        () -> PipeType.carrying(ContentKind.ITEMS, 8).and(ContentKind.LIQUIDS, 1_000));
        lists.stores().add("test", BATTERY, 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000, 100));
        source.items.addAll(List.of("ore", "ore", "ore"));
    }

    @Test
    void aNewPipeLeavesChestsAlone() {
        pipes();
        run(10_000);

        assertThat(source.items).hasSize(3);
        assertThat(target.items).isEmpty();
    }

    @Test
    void movesFromThePullingToThePushingFace() {
        pipes();
        connectChests();
        run(3_000);

        assertThat(source.items).isEmpty();
        assertThat(target.items).containsExactly("ore", "ore", "ore");
    }

    @Test
    void aSettingIsSavedAtOnceAndWorksAfterLoadingAgain() {
        Host first = pipes();
        connectChests();
        assertThat(first.saves).isEqualTo(1);

        SavedData one = blocks.unload(at(1));
        SavedData two = blocks.unload(at(2));
        blocks = fresh();
        load(1, one).beside.put(Face.WEST, source);
        load(2, two).beside.put(Face.EAST, target);
        run(3_000);

        assertThat(target.items).hasSize(3);
    }

    @Test
    void aPipeThatChangesShapeKeepsItsSettingsAndDropsNothing() {
        pipes();
        connectChests();

        SavedData next = blocks.replace(at(1), BlockKind.PIPE, PIPE, null);
        assertThat(blocks.remove(at(1))).isEmpty();
        load(1, next).beside.put(Face.WEST, source);
        run(3_000);

        assertThat(target.items).hasSize(3);
    }

    @Test
    void aBrokenPipeDropsAPlainItemAndCutsTheLine() {
        pipes();
        connectChests();

        var removed = blocks.remove(at(2)).orElseThrow();
        run(3_000);

        assertThat(removed.item()).isEmpty();
        assertThat(removed.drops()).isEmpty();
        assertThat(source.items).hasSize(3);
    }

    @Test
    void aSetAmountSurvivesLoadingThePipeAgain() {
        Host first = pipes();
        assertThat(blocks.setPipeFace(
                        at(1),
                        Face.WEST,
                        PipeFace.of(
                                FaceMode.PULL, Filter.of(List.of("ore"), false).withSetAmount("ore", 5))))
                .isTrue();

        SavedData saved = blocks.unload(at(1));
        blocks = fresh();
        load(1, saved).beside.put(Face.WEST, source);

        assertThat(blocks.readout(at(1))
                        .orElseThrow()
                        .pipe()
                        .get(Face.WEST)
                        .filter()
                        .setAmount("ore"))
                .isEqualTo(5);
    }

    @Test
    void aDugUpPipeKeepsNoSetAmount() {
        pipes();
        assertThat(blocks.setPipeFace(
                        at(1),
                        Face.WEST,
                        PipeFace.of(
                                FaceMode.PULL, Filter.of(List.of("ore"), false).withSetAmount("ore", 5))))
                .isTrue();

        var removed = blocks.remove(at(1)).orElseThrow();

        assertThat(removed.item()).isEmpty();
        assertThat(removed.drops()).isEmpty();
    }

    @Test
    void aPrivateMachineServesOnlyPipesOfItsOwnerAlsoWhenItBecomesPrivateLater() {
        machineAtTheSource();
        pipes();
        connectChests();
        blocks.own(at(0), OWNER);
        blocks.own(at(1), STRANGER);
        blocks.own(at(2), STRANGER);

        blocks.setPrivate(at(0), true);
        run(20_000);
        assertThat(source.items).hasSize(3);

        blocks.setPrivate(at(0), false);
        run(20_000);
        assertThat(source.items).isEmpty();
    }

    @Test
    void thePipesOfTheOwnerServeAPrivateMachine() {
        machineAtTheSource();
        pipes();
        connectChests();
        blocks.own(at(0), OWNER);
        blocks.own(at(1), OWNER);
        blocks.setPrivate(at(0), true);
        run(3_000);

        assertThat(source.items).isEmpty();
    }

    @Test
    void thePipesOfATrustedPlayerReachAPrivateMachineUntilTheyAreNotTrusted() {
        machineAtTheSource();
        pipes();
        connectChests();
        blocks.own(at(0), OWNER);
        blocks.own(at(1), STRANGER);
        blocks.own(at(2), STRANGER);
        blocks.setPrivate(at(0), true);
        blocks.trust(at(0), STRANGER, true);
        run(3_000);
        assertThat(source.items).isEmpty();

        blocks.trust(at(0), STRANGER, false);
        source.items.add("ore");
        run(20_000);
        assertThat(source.items).hasSize(1);
    }

    @Test
    void aClosedFaceOfAMachineStopsPipes() {
        machineAtTheSource();
        pipes();
        connectChests();
        blocks.setFace(at(0), Face.EAST, false);
        run(20_000);
        assertThat(source.items).hasSize(3);

        blocks.setFace(at(0), Face.EAST, true);
        run(20_000);
        assertThat(source.items).isEmpty();
    }

    /** Its owner and closed faces are unknown, so nobody can say whether the pipe may use it. */
    @Test
    void ourOwnBlockThatIsNotLoadedYetIsLeftAlone() {
        ownSource = at(0);
        pipes();
        connectChests();
        run(20_000);
        assertThat(source.items).hasSize(3);

        machineAtTheSource();
        run(20_000);
        assertThat(source.items).isEmpty();
    }

    @Test
    void aBlockLargerThanOneCellIsPrivateInAllOfThem() {
        ownSource = at(-1);
        blocks.load(ownSource, BlockKind.STORE, BATTERY, null, Face.UP, new Host());
        blocks.own(ownSource, OWNER);
        blocks.setPrivate(ownSource, true);
        pipes();
        connectChests();
        run(20_000);
        assertThat(source.items).hasSize(3);

        blocks.setPrivate(ownSource, false);
        run(20_000);
        assertThat(source.items).isEmpty();
    }

    @Test
    void aMachineThatIsOffIsLeftAlone() {
        blocks.load(at(0), BlockKind.STORE, BATTERY, new SavedData(99, Map.of()), Face.UP, new Host());
        ownSource = at(0);
        pipes();
        connectChests();
        run(20_000);

        assertThat(source.items).hasSize(3);
    }

    @Test
    void aPipeMadePrivateLeavesAnOpenOne() {
        pipes();
        connectChests();
        blocks.own(at(1), OWNER);
        blocks.own(at(2), OWNER);

        blocks.setPrivate(at(1), true);
        run(20_000);
        assertThat(source.items).hasSize(3);

        blocks.setPrivate(at(2), true);
        run(20_000);
        assertThat(source.items).isEmpty();
    }

    @Test
    void aChestThatThrowsOnlyDropsOut() {
        pipes();
        connectChests();
        source.failing = true;
        run(3_000);

        assertThat(blocks.problems()).isEmpty();
        assertThat(events).isEmpty();

        source.failing = false;
        run(20_000);
        assertThat(target.items).hasSize(3);
    }

    @Test
    void aChestThatKeepsThrowingIsTriedAfterOneTwoFourAndThenEveryEight() {
        pipes();
        connectChests();
        source.failing = true;
        List<Integer> tries = new ArrayList<>();
        for (int millis = 0; millis < 60_000 && tries.size() < 6; millis += 50) {
            int before = source.asked;
            run(50);
            if (source.asked > before) {
                tries.add(millis);
            }
        }

        assertThat(tries).hasSize(6);
        assertThat(IntStream.range(1, 6).map(i -> tries.get(i) - tries.get(i - 1)))
                .containsExactly(1_000, 2_000, 4_000, 8_000, 8_000);
    }

    @Test
    void anErrorPausesTheLineAndIsListedUntilItIsResumed() {
        Host first = pipes();
        connectChests();
        first.blind = true;
        run(3_000);

        assertThat(blocks.problems()).containsExactly(new Problem(at(1), PIPE, Readout.State.FAILED, "broken chest"));
        assertThat(events).hasSize(1).first().isInstanceOf(LinePaused.class);

        first.blind = false;
        assertThat(blocks.resume(at(2))).isTrue();
        run(3_000);
        assertThat(blocks.problems()).isEmpty();
        assertThat(target.items).hasSize(3);
    }

    @Test
    void aPipeFromANewerVersionStaysOffAndIsKeptUntouched() {
        SavedData newer = new SavedData(99, Map.of("Secret", 1));
        load(1, newer);

        assertThat(blocks.setPipeFace(at(1), Face.WEST, PULL)).isFalse();
        run(5_000);
        assertThat(blocks.unload(at(1))).isEqualTo(newer);
    }

    @Test
    void anAdminStopsPipesFromPullingOutOfChestsAtOnce() {
        boolean[] allowed = {false};
        lists.pipeRules().pullFromChests(() -> allowed[0]);
        pipes();
        connectChests();
        run(20_000);
        assertThat(source.items).hasSize(3);

        allowed[0] = true;
        run(20_000);
        assertThat(source.items).isEmpty();
    }

    @Test
    void theSwitchForChestsLeavesOurOwnBlocksAndPushingAlone() {
        lists.pipeRules().pullFromChests(() -> false);
        machineAtTheSource();
        pipes();
        connectChests();
        run(3_000);

        assertThat(target.items).hasSize(3);
    }

    @Test
    void aGuardWithAnErrorOfItsOwnRefusesAndStopsNothingElse() {
        lists.pipeRules().guard("claims", use -> {
            throw new AssertionError("broken guard");
        });
        pipes();
        connectChests();

        run(3_000);

        assertThat(source.items).hasSize(3);
    }

    @Test
    void aProtectionModIsToldWhichShipAPipeIsOn() {
        List<PipeUse> asked = new ArrayList<>();
        lists.pipeRules().guard("claims", asked::add);
        blocks = new PlacedBlocks<>("world", "7", lists, new TextItems(), bus, log);
        pipes();
        connectChests();
        run(3_000);

        assertThat(asked)
                .isNotEmpty()
                .allSatisfy(use -> assertThat(use.block().grid()).isEqualTo("7"));
    }

    @Test
    void aProtectionModIsAskedOnEveryMoveForBothEnds() {
        List<PipeUse> asked = new ArrayList<>();
        BlockPos[] refused = {Host.CHEST};
        machineAtTheSource();
        lists.pipeRules().guard("claims", use -> {
            asked.add(use);
            return !use.block().pos().equals(refused[0]);
        });
        pipes();
        connectChests();
        blocks.own(at(1), OWNER);
        run(20_000);
        assertThat(source.items).hasSize(3);
        assertThat(asked)
                .contains(
                        new PipeUse(OWNER, new BlockAddress("world", at(0))),
                        new PipeUse(null, new BlockAddress("world", Host.CHEST)));

        refused[0] = at(0);
        run(20_000);
        assertThat(source.items).hasSize(3);

        refused[0] = null;
        run(20_000);
        assertThat(source.items).isEmpty();
    }

    @Test
    void oneRefusalIsEnoughAndAGuardThatIsGoneIsNotAsked() {
        lists.pipeRules().guard("kind", use -> true);
        Subscription strict = lists.pipeRules().guard("strict", use -> false);
        pipes();
        connectChests();
        run(20_000);
        assertThat(source.items).hasSize(3);

        strict.close();
        run(20_000);
        assertThat(source.items).isEmpty();
    }

    /** Refusing is the safe side, and a pipe asks every few seconds, so the log is told only once. */
    @Test
    void aProtectionModThatFailsRefusesAndIsNamedOnce() {
        lists.pipeRules().guard("claims", use -> {
            throw new IllegalStateException("broken claims");
        });
        pipes();
        connectChests();
        run(60_000);

        assertThat(source.items).hasSize(3);
        assertThat(blocks.problems()).isEmpty();
        assertThat(log.lines.stream().filter(line -> line.contains("claims"))).hasSize(1);
    }

    @Test
    void onlyAPipeHasPipeFaces() {
        machineAtTheSource();

        assertThat(blocks.setPipeFace(at(0), Face.WEST, PULL)).isFalse();
        assertThat(blocks.setPipeFace(at(9), Face.WEST, PULL)).isFalse();
    }

    @Test
    void aBlockWhoseDataCannotBeReadIsClosedToPipes() {
        ownSource = at(0);
        blocks.load(at(0), BlockKind.STORE, BATTERY, new SavedData(99, Map.of()), Face.UP, new Host());
        pipes();
        connectChests();
        blocks.own(at(1), OWNER);
        run(10_000);

        assertThat(source.items).hasSize(3);
    }

    private void machineAtTheSource() {
        ownSource = at(0);
        blocks.load(at(0), BlockKind.STORE, BATTERY, null, Face.UP, new Host());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
        "test:oil, PUSH, true, liquid",
        "test:water, PUSH, false, liquid",
        "test:oil, PULL, false, liquid",
        "test:oil, PUSH, false, gas"
    })
    void aPipeFillsAFuelTankWithFuelsOnlyAndNeverDrainsIt(String liquid, FaceMode mode, boolean moves, String state) {
        String cargo = state.equals("gas") ? ContentKind.GASES : ContentKind.LIQUIDS;
        lists.pipes().add("test", "test:gas_pipe", 0, () -> PipeType.carrying(ContentKind.GASES, 1_000));
        var barrel = new net.ofatech.technicalcore.domain.liquid.Tank(
                cargo, 1_000, new net.ofatech.technicalcore.domain.liquid.TankData(liquid, 100));
        lists.sources()
                .add(
                        "test",
                        "test:generator",
                        0,
                        () -> net.ofatech.technicalcore.domain.machine.SourceType.of(PowerKind.ELECTRICITY, 1)
                                .fuelTank(10_000));
        blocks.load(at(3), BlockKind.SOURCE, "test:generator", null, Face.UP, new Host());
        String pipe = state.equals("gas") ? "test:gas_pipe" : PIPE;
        Host first = new Host();
        blocks.load(at(1), BlockKind.PIPE, pipe, null, Face.UP, first);
        first.beside.put(Face.WEST, barrel);
        Host second = new Host();
        blocks.load(at(2), BlockKind.PIPE, pipe, null, Face.UP, second);
        second.own.put(Face.EAST, at(3));
        if (mode == FaceMode.PUSH) {
            assertThat(blocks.setPipeFace(at(1), Face.WEST, PULL)).isTrue();
            assertThat(blocks.setPipeFace(at(2), Face.EAST, PUSH)).isTrue();
        } else {
            // The other way round: what the generator holds must stay there.
            blocks.remove(at(3));
            blocks.load(
                    at(3),
                    BlockKind.SOURCE,
                    "test:generator",
                    net.ofatech.technicalcore.domain.machine.MachineFormats.GENERATOR.write(
                            new net.ofatech.technicalcore.domain.machine.MachineBlock<>(
                                    "test:generator",
                                    net.ofatech.technicalcore.domain.machine.Access.NOBODY,
                                    new net.ofatech.technicalcore.domain.machine.GeneratorData(
                                            60_000,
                                            0,
                                            0,
                                            new net.ofatech.technicalcore.domain.liquid.TankData(liquid, 100)))),
                    Face.UP,
                    new Host());
            assertThat(blocks.setPipeFace(at(2), Face.EAST, PULL)).isTrue();
            assertThat(blocks.setPipeFace(at(1), Face.WEST, PUSH)).isTrue();
        }

        run(3_000);

        var held = blocks.readout(at(3)).orElseThrow().tanks().getFirst().contents();
        if (mode == FaceMode.PULL) {
            assertThat(held.amount()).isEqualTo(100);
            assertThat(barrel.data().amount()).isEqualTo(100);
        } else {
            assertThat(barrel.data().content() == null).isEqualTo(moves);
        }
    }

    @Test
    void aPipeCannotPushALiquidIntoAHighHeatSource() {
        var barrel = new net.ofatech.technicalcore.domain.liquid.Tank(
                ContentKind.LIQUIDS, 1_000, new net.ofatech.technicalcore.domain.liquid.TankData("test:oil", 100));
        new OwnBlocks(
                        lists,
                        new net.ofatech.technicalcore.fakes.FakeSettings().api,
                        net.ofatech.technicalcore.fakes.FakeMaterials.WATER)
                .setup(null);
        Host firebox = new Host();
        blocks.load(at(3), BlockKind.SOURCE, "technicalcore:high_heat_firebox", null, Face.UP, firebox);
        Host first = load(1, null);
        first.beside.put(Face.WEST, barrel);
        load(2, null).own.put(Face.EAST, at(3));
        assertThat(blocks.setPipeFace(at(1), Face.WEST, PULL)).isTrue();
        assertThat(blocks.setPipeFace(at(2), Face.EAST, PUSH)).isTrue();

        run(3_000);

        assertThat(barrel.data().amount()).isEqualTo(100);
        assertThat(blocks.readout(at(3)).orElseThrow().tanks()).isEmpty();
    }

    /** @return the host of the first pipe */
    private Host pipes() {
        Host first = load(1, null);
        first.beside.put(Face.WEST, source);
        first.own.put(Face.WEST, ownSource);
        load(2, null).beside.put(Face.EAST, target);
        return first;
    }

    private void connectChests() {
        assertThat(blocks.setPipeFace(at(1), Face.WEST, PULL)).isTrue();
        assertThat(blocks.setPipeFace(at(2), Face.EAST, PUSH)).isTrue();
    }

    private Host load(int x, SavedData saved) {
        Host host = new Host();
        blocks.load(at(x), BlockKind.PIPE, PIPE, saved, Face.UP, host);
        return host;
    }

    private PlacedBlocks<String> fresh() {
        return new PlacedBlocks<>("world", "", lists, new TextItems(), bus, log);
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    /** One item in each slot. */
    private static final class Chest implements Container {
        private final List<String> items = new ArrayList<>();
        private boolean failing;
        private int asked;

        @Override
        public Object identity() {
            return this;
        }

        @Override
        public String cargo() {
            return ContentKind.ITEMS;
        }

        @Override
        public int slots() {
            if (failing) {
                asked++;
                othermod.Foreign.fail("broken chest");
            }
            return items.size();
        }

        @Override
        public String offered(int slot) {
            return slot < items.size() ? items.get(slot) : null;
        }

        @Override
        public long move(int slot, long most, Container into) {
            ((Chest) into).items.add(items.remove(slot));
            return 1;
        }
    }
}
