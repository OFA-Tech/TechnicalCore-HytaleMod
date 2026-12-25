package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.MachineActions.Purse;
import net.ofatech.technicalcore.application.machine.MachineActions.Visitor;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.Container;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class MachineActionsTest {

    private static final BlockPos POS = new BlockPos(0, 0, 0);
    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 1));
    private static final Visitor NEAR_OWNER = new Visitor(OWNER, false, 2, 5);
    private static final Visitor STRANGER = new Visitor(PlayerId.of(new UUID(2, 2)), false, 2, 5);
    private static final PipeFace PULL = PipeFace.of(FaceMode.PULL, Filter.NONE);
    private static final Visitor ADMIN = new Visitor(PlayerId.of(new UUID(3, 3)), true, 2, 5);

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
    private final Pocket pocket = new Pocket();
    private final Host host = new Host();
    private final MachineActions<String> furnace;

    MachineActionsTest() {
        lists.machines()
                .add(
                        "test",
                        "test:furnace",
                        0,
                        () -> MachineType.of(
                                "Furnace",
                                List.of(
                                        MachineType.Tier.of(1_000, 500, Map.of()),
                                        MachineType.Tier.of(2_000, 1_000, Map.of("copper", 1, "iron", 1)),
                                        MachineType.Tier.of(3_000, 2_000, Map.of("copper", 1))),
                                1));
        lists.sources()
                .add(
                        "test",
                        "test:generator",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 1_000).capacity(1_000));
        lists.stores().add("test", "test:battery", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 9_000, 2_000));
        lists.upgrades().add("test", "test:speed", 0, () -> UpgradeType.of("speed", 100));
        blocks.load(POS, BlockKind.MACHINE, "test:furnace", null, Face.UP, host);
        blocks.own(POS, OWNER);
        furnace = new MachineActions<>(blocks, POS);
    }

    @Test
    void everyChangeIsRefusedForAStrangerFromFarAwayAndOnAnotherBlock() {
        pocket.items.addAll(List.of("speed", "copper", "iron"));
        Map<String, Function<Visitor, Result<?>>> changes = Map.of(
                "face", who -> furnace.setFace(who, Face.UP, false),
                "private", who -> furnace.setPrivate(who, true),
                "mode", who -> furnace.setMode(who, Readout.Mode.TO_SHAFT),
                "add upgrade", who -> furnace.addUpgrade(who, "speed", pocket),
                "remove upgrade", who -> furnace.removeUpgrade(who, 0, pocket),
                "tier", who -> furnace.raiseTier(who, 1, pocket));
        Readout before = blocks.readout(POS).orElseThrow();

        changes.forEach((name, change) -> {
            assertThat(change.apply(STRANGER).error().code()).as(name).isEqualTo("Machine.NotOwner");
            for (double distance : new double[] {5.1, Double.NaN}) {
                assertThat(change.apply(new Visitor(OWNER, false, distance, 5))
                                .error()
                                .code())
                        .as(name)
                        .isEqualTo("Machine.TooFar");
            }
        });
        assertThat(blocks.readout(POS)).contains(before);

        blocks.remove(POS);
        blocks.load(POS, BlockKind.MACHINE, "test:furnace", null, Face.UP, new Host());
        blocks.own(POS, OWNER);
        changes.forEach((name, change) ->
                assertThat(change.apply(NEAR_OWNER).error().code()).as(name).isEqualTo("Machine.Gone"));
        assertThat(pocket.items).containsExactly("speed", "copper", "iron");
    }

    @Test
    void aPrivateMachineIsReadOnlyByItsOwnerAndAdmins() {
        assertThat(furnace.view(STRANGER).isSuccess()).isTrue();

        assertThat(furnace.setPrivate(NEAR_OWNER, true).isSuccess()).isTrue();

        assertThat(furnace.view(STRANGER).error().code()).isEqualTo("Machine.Private");
        assertThat(furnace.view(NEAR_OWNER).value().access().closed()).isTrue();
        assertThat(furnace.view(ADMIN).isSuccess()).isTrue();
        assertThat(blocks.access(POS).owner()).isEqualTo(OWNER);
    }

    @Test
    void onlyAConverterCanBeSwitched() {
        BlockPos pos = new BlockPos(5, 0, 0);
        lists.converters().add("test", "test:converter", 0, () -> ConverterType.of(1_000, 1_000, 120));
        blocks.load(pos, BlockKind.CONVERTER, "test:converter", null, Face.EAST, new Host());
        blocks.own(pos, OWNER);
        MachineActions<String> converter = new MachineActions<>(blocks, pos);

        assertThat(converter.setMode(STRANGER, Readout.Mode.TO_SHAFT).error().code())
                .isEqualTo("Machine.NotOwner");
        assertThat(converter.view(NEAR_OWNER).value().mode()).isEqualTo(Readout.Mode.TO_CABLE);
        assertThat(converter.setMode(NEAR_OWNER, Readout.Mode.TO_SHAFT).isSuccess())
                .isTrue();
        assertThat(converter.view(NEAR_OWNER).value().mode()).isEqualTo(Readout.Mode.TO_SHAFT);

        assertThat(furnace.setMode(NEAR_OWNER, Readout.Mode.TO_SHAFT).error().code())
                .isEqualTo("Machine.NoMode");
    }

    @Test
    void aPipeFaceIsSetOnlyByWhoMayChangeThePipeAndUseTheBlockBesideIt() {
        MachineActions<String> pipe = pipe();
        List<Face> asked = new ArrayList<>();

        assertThat(pipe.setPipeFace(STRANGER, Face.WEST, PULL, asked::add)
                        .error()
                        .code())
                .isEqualTo("Machine.NotOwner");
        assertThat(pipe.setPipeFace(new Visitor(OWNER, false, 5.1, 5), Face.WEST, PULL, asked::add)
                        .error()
                        .code())
                .isEqualTo("Machine.TooFar");
        assertThat(asked).isEmpty();

        assertThat(pipe.setPipeFace(NEAR_OWNER, Face.WEST, PULL, face -> false)
                        .error()
                        .code())
                .isEqualTo("Machine.NotAllowedThere");
        assertThat(pipe.view(NEAR_OWNER).value().pipe()).isEmpty();

        assertThat(pipe.setPipeFace(NEAR_OWNER, Face.WEST, PULL, asked::add).isSuccess())
                .isTrue();
        assertThat(asked).containsExactly(Face.WEST);
        assertThat(pipe.view(NEAR_OWNER).value().pipe()).isEqualTo(Map.of(Face.WEST, PULL));
    }

    /** Otherwise the player sees a side that pulls, and nothing ever moves. */
    @Test
    void aPipeFaceTheRulesRefuseIsNotSet() {
        MachineActions<String> pipe = pipe();
        pipeHost.beside.put(Face.WEST, new NoItems());
        lists.pipeRules().pullFromChests(() -> false);

        assertThat(pipe.setPipeFace(NEAR_OWNER, Face.WEST, PULL, face -> true)
                        .error()
                        .code())
                .isEqualTo("Machine.NotAllowedThere");
        assertThat(pipe.setPipeFace(NEAR_OWNER, Face.WEST, PipeFace.of(FaceMode.PUSH, Filter.NONE), face -> true)
                        .isSuccess())
                .isTrue();
        assertThat(pipe.setPipeFace(NEAR_OWNER, Face.EAST, PULL, face -> true).isSuccess())
                .as("nothing is there yet")
                .isTrue();
    }

    private static final class NoItems implements Container {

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
            return 0;
        }

        @Override
        public String offered(int slot) {
            return null;
        }

        @Override
        public long move(int slot, long most, Container into) {
            return 0;
        }
    }

    @Test
    void aPipeFaceThatTouchesNoBlockIsSetWithoutAsking() {
        MachineActions<String> pipe = pipe();

        for (FaceMode mode : List.of(FaceMode.CLOSED, FaceMode.CONNECT)) {
            assertThat(pipe.setPipeFace(NEAR_OWNER, Face.WEST, PipeFace.of(mode, Filter.NONE), face -> false)
                            .isSuccess())
                    .as(mode.name())
                    .isTrue();
        }
    }

    @Test
    void onlyAPipeHasPipeFaces() {
        assertThat(furnace.setPipeFace(NEAR_OWNER, Face.WEST, PULL, face -> true)
                        .error()
                        .code())
                .isEqualTo("Machine.NoPipe");
        assertThat(furnace.view(NEAR_OWNER).value().pipe()).isEmpty();
    }

    private final Host pipeHost = new Host();

    private MachineActions<String> pipe() {
        BlockPos pos = new BlockPos(7, 0, 0);
        lists.pipes()
                .add(
                        "test",
                        "test:pipe",
                        0,
                        () -> PipeType.carrying(ContentKind.ITEMS, 8).and(ContentKind.LIQUIDS, 1_000));
        blocks.load(pos, BlockKind.PIPE, "test:pipe", null, Face.UP, pipeHost);
        blocks.own(pos, OWNER);
        return new MachineActions<>(blocks, pos);
    }

    @Test
    void aMachineWithoutAnOwnerCannotBeMadePrivate() {
        blocks.own(POS, null);

        assertThat(furnace.setPrivate(ADMIN, true).error().code()).isEqualTo("Machine.NoOwner");
    }

    @Test
    void anUpgradeMovesFromThePlayerIntoTheMachineAndBack() {
        pocket.items.addAll(List.of("speed", "speed"));

        assertThat(furnace.addUpgrade(NEAR_OWNER, "speed", pocket).isSuccess()).isTrue();
        assertThat(furnace.addUpgrade(NEAR_OWNER, "speed", pocket).error().code())
                .isEqualTo("Machine.NoUpgradeSlot");
        assertThat(pocket.items).containsExactly("speed");
        assertThat(furnace.view(NEAR_OWNER).value().upgrades()).containsExactly("speed");

        assertThat(furnace.removeUpgrade(NEAR_OWNER, 0, pocket).isSuccess()).isTrue();
        assertThat(furnace.removeUpgrade(NEAR_OWNER, 0, pocket).error().code()).isEqualTo("Machine.NoUpgrade");
        assertThat(pocket.items).containsExactly("speed", "speed");
    }

    @Test
    void onlyAnItemThatIsAnUpgradeAndThatThePlayerHasGoesIn() {
        pocket.items.add("dirt");

        assertThat(furnace.addUpgrade(NEAR_OWNER, "dirt", pocket).error().code())
                .isEqualTo("Machine.NotAnUpgrade");
        assertThat(furnace.addUpgrade(NEAR_OWNER, "speed", pocket).error().code())
                .isEqualTo("Machine.NotEnoughItems");
        assertThat(pocket.items).containsExactly("dirt");
    }

    @Test
    void aTierTakesItsFullPriceOrNothing() {
        pocket.items.add("copper");
        assertThat(furnace.raiseTier(NEAR_OWNER, 1, pocket).error().code()).isEqualTo("Machine.NotEnoughItems");
        assertThat(pocket.items).containsExactly("copper");

        pocket.items.add("iron");
        assertThat(furnace.raiseTier(NEAR_OWNER, 1, pocket).isSuccess()).isTrue();
        assertThat(pocket.items).isEmpty();
        assertThat(furnace.view(NEAR_OWNER).value().tier()).isEqualTo(2);
        assertThat(furnace.view(NEAR_OWNER).value().capacity()).isEqualTo(2_000);
        assertThat(blocks.remove(POS).orElseThrow().drops()).containsExactlyInAnyOrder("copper", "iron");
    }

    @Test
    void aSecondClickOnTheSameTierButtonDoesNotBuyTheNextTier() {
        pocket.items.addAll(List.of("copper", "iron", "copper"));
        furnace.raiseTier(NEAR_OWNER, 1, pocket);

        assertThat(furnace.raiseTier(NEAR_OWNER, 1, pocket).error().code()).isEqualTo("Machine.TierChanged");
        assertThat(pocket.items).containsExactly("copper");
        assertThat(furnace.raiseTier(NEAR_OWNER, 2, pocket).isSuccess()).isTrue();
        assertThat(furnace.raiseTier(NEAR_OWNER, 3, pocket).error().code()).isEqualTo("Machine.HighestTier");
    }

    @Test
    void movedItemsAreSavedAtOnce() {
        pocket.items.addAll(List.of("speed", "copper", "iron"));
        int before = host.saves;

        furnace.addUpgrade(NEAR_OWNER, "speed", pocket);
        furnace.raiseTier(NEAR_OWNER, 1, pocket);
        furnace.removeUpgrade(NEAR_OWNER, 0, pocket);

        assertThat(host.saves).isEqualTo(before + 3);
    }

    @Test
    void theReadoutSaysWhatAMachineIsDoing() {
        assertThat(state()).isEqualTo(Readout.State.IDLE);

        host.inputs.add("ore");
        blocks.step(50);
        assertThat(state()).isEqualTo(Readout.State.NO_POWER);
        assertThat(blocks.readout(POS).orElseThrow().jobJoules()).isEqualTo(500);

        host.failing = true;
        blocks.remove(POS);
        blocks.load(POS, BlockKind.MACHINE, "test:furnace", null, Face.UP, host);
        blocks.step(50);
        assertThat(state()).isEqualTo(Readout.State.FAILED);
    }

    @Test
    void aStoppedMachineRunsAgainAfterResume() {
        host.failing = true;
        blocks.step(50);
        host.failing = false;
        blocks.step(50);
        assertThat(state()).isEqualTo(Readout.State.FAILED);

        assertThat(blocks.resume(POS)).isTrue();
        blocks.step(50);

        assertThat(state()).isEqualTo(Readout.State.IDLE);
        assertThat(blocks.resume(POS)).isFalse();
    }

    @Test
    void generatorsBatteriesAndBlocksThatAreOffHaveAReadoutToo() {
        Host fuelled = new Host();
        BlockPos generator = new BlockPos(5, 0, 0);
        blocks.load(generator, BlockKind.SOURCE, "test:generator", null, Face.UP, fuelled);
        blocks.step(50);
        assertThat(blocks.readout(generator).orElseThrow().state()).isEqualTo(Readout.State.NO_FUEL);
        fuelled.fuel = 1;
        blocks.step(50);
        assertThat(blocks.readout(generator).orElseThrow().state()).isEqualTo(Readout.State.BURNING);
        for (int i = 0; i < 40; i++) {
            blocks.step(50);
        }
        assertThat(blocks.readout(generator).orElseThrow().state()).isEqualTo(Readout.State.FULL);

        BlockPos battery = new BlockPos(6, 5, 0);
        blocks.load(battery, BlockKind.STORE, "test:battery", null, Face.UP, new Host());
        assertThat(blocks.readout(battery).orElseThrow().capacity()).isEqualTo(9_000);
        assertThat(blocks.readout(battery).orElseThrow().state()).isEqualTo(Readout.State.READY);

        BlockPos gone = new BlockPos(7, 5, 0);
        blocks.load(gone, BlockKind.MACHINE, "gone:machine", null, Face.UP, new Host());
        assertThat(blocks.readout(gone).orElseThrow().state()).isEqualTo(Readout.State.TYPE_MISSING);
        BlockPos newer = new BlockPos(8, 5, 0);
        blocks.load(newer, BlockKind.STORE, "test:battery", new SavedData(99, Map.of()), Face.UP, new Host());
        assertThat(blocks.readout(newer).orElseThrow().state()).isEqualTo(Readout.State.UNREADABLE);

        assertThat(blocks.readout(new BlockPos(99, 0, 0))).isEmpty();
    }

    private Readout.State state() {
        return blocks.readout(POS).orElseThrow().state();
    }

    private static final class Pocket implements Purse<String> {
        private final List<String> items = new ArrayList<>();

        @Override
        public Optional<List<String>> take(Map<String, Integer> wanted) {
            List<String> taken = new ArrayList<>();
            List<String> left = new ArrayList<>(items);
            for (Map.Entry<String, Integer> entry : wanted.entrySet()) {
                for (int i = 0; i < entry.getValue(); i++) {
                    if (!left.remove(entry.getKey())) {
                        return Optional.empty();
                    }
                    taken.add(entry.getKey());
                }
            }
            items.clear();
            items.addAll(left);
            return Optional.of(taken);
        }

        @Override
        public void give(String stack) {
            items.add(stack);
        }

        @Override
        public void giveNew(String item) {
            items.add(item);
        }
    }
}
