package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.BigTankSave;
import net.ofatech.technicalcore.domain.liquid.Bucket;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineItems;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.structure.Ground;
import net.ofatech.technicalcore.domain.structure.Site;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class BigTankBlocksTest {
    private static final String MAIN = "technicalcore:big_tank";
    private static final String CASING = "technicalcore:big_tank_casing";
    private static final String MAIN_ASSET = "TechnicalCore_Big_Tank";
    private static final String CASING_ASSET = "TechnicalCore_Big_Tank_Casing";
    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 1));
    private static final PlayerId OTHER = PlayerId.of(new UUID(2, 2));
    private static final BlockPos START = new BlockPos(31, 15, 31);
    private static final BlockPos PART = new BlockPos(32, 15, 32);
    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final World world = new World();
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log);

    @Test
    void capacityIsEightOrdinaryTanks() {
        capacity(16_000_000);
        main(null);
        assertThat(readout().contents().capacity()).isEqualTo(128_000_000);
    }

    @Test
    void hugeAddonCapacitySaturatesBeforeMultiplying() {
        capacity(1_000_000_000_000L);
        main(null);
        assertThat(readout().contents().capacity()).isEqualTo(TankData.MOST);
    }

    @Test
    void onlyCasingsWithTheMainOwnersKnownIdentityCompleteTheShape() {
        capacity(16_000_000);
        main(save(0));
        shape();
        assertThat(readout().state()).isEqualTo(Readout.State.READY);
        blocks.unload(PART);
        casing(PART, OTHER);
        assertThat(readout().state()).isNotEqualTo(Readout.State.READY);
        blocks.unload(PART);
        casing(PART, null);
        assertThat(readout().state()).isNotEqualTo(Readout.State.READY);
    }

    @Test
    void restartAndUnloadedPartKeepTheCrossChunkTanksLiquidAndCasingOwner() {
        capacity(16_000_000);
        main(save(5000));
        shape();
        blocks.step(50);
        SavedData part = blocks.unload(PART);
        world.unloaded.add(PART);
        assertThat(readout().state()).isNotEqualTo(Readout.State.READY);
        SavedData saved = blocks.unload(START);
        assertThat(BigTankSave.FORMAT.read(saved).value().value().data().completed())
                .isPositive();
        main(saved);
        assertThat(readout().contents().amount()).isEqualTo(5000);
        world.unloaded.remove(PART);
        load(PART, false, part, null);
        assertThat(readout().state()).isEqualTo(Readout.State.READY);
    }

    @Test
    void liquidProtectsTheMainAndEveryCasingWithoutNeedingACompleteShape() {
        capacity(16_000_000);
        main(save(1));
        shape();
        world.cells.remove(PART);
        blocks.unload(PART);
        assertThat(blocks.bigTankMayChange(START, world::cell)).isFalse();
        assertThat(world.cells.keySet().stream()
                        .filter(at -> !at.equals(START))
                        .allMatch(at -> !blocks.bigTankMayChange(at, world::cell)))
                .isTrue();
    }

    @Test
    void anUnloadedPossibleMainRefusesCasingRemovalAtTheChunkEdge() {
        casing(PART, OWNER);
        world.unloaded.add(START);
        assertThat(blocks.bigTankMayChange(PART, world::cell)).isFalse();
        world.unloaded.remove(START);
        assertThat(blocks.bigTankMayChange(PART, world::cell)).isTrue();
    }

    @Test
    void aSecondPossibleMainProtectsCasingEvenIfTheFirstIsEmpty() {
        capacity(16_000_000);
        main(save(0));
        BlockPos other = new BlockPos(33, 15, 31);
        load(other, true, save(1), OWNER, Face.NORTH);
        casing(PART, OWNER);
        assertThat(blocks.bigTankMayChange(PART, world::cell)).isFalse();
    }

    @Test
    void unknownOrDifferentCasingPlacerDoesNotJoinALoadedFilledTank() {
        capacity(16_000_000);
        main(save(1));
        casing(PART, OTHER);
        assertThat(blocks.bigTankMayChange(PART, world::cell)).isTrue();
        blocks.unload(PART);
        casing(PART, null);
        assertThat(blocks.bigTankMayChange(PART, world::cell)).isTrue();
    }

    @Test
    void unrelatedChangeDoesNotReadAnUnreadableTankSomewhereElse() {
        capacity(16_000_000);
        main(save(1));
        BlockPos stone = new BlockPos(70, 15, 70);
        assertThat(blocks.bigTankMayChange(stone, at -> {
                    assertThat(at).isEqualTo(stone);
                    return new Site.Cell("Rock_Stone", at, Set.of(at));
                }))
                .isTrue();
    }

    @Test
    void anIncompleteTankLetsBucketsDrainButDoesNotTakeBucketsAndCasingsHaveNoBucketPort() {
        capacity(16_000_000);
        main(save(1_000_000));
        casing(PART, OWNER);
        var pocket = new TankBlocksTest.Pocket();
        pocket.giveNew("bucket");
        var buckets = List.of(new Bucket("bucket", "water", "sciencecore:water"));
        assertThat(blocks.fillBucket(PART, buckets, pocket).isFailure()).isTrue();
        assertThat(blocks.fillBucket(START, buckets, pocket).isSuccess()).isTrue();
        assertThat(blocks.emptyBucket(START, buckets, pocket).isFailure()).isTrue();
        assertThat(readout().contents().amount()).isZero();
    }

    @Test
    void bucketsFollowTheOrdinaryTankRuleEvenWhileTheShapeIsIncomplete() {
        capacity(16_000_000);
        main(save(2_000_000));
        var pocket = new TankBlocksTest.Pocket();
        pocket.giveNew("bucket");
        pocket.giveNew("bucket");
        var buckets = List.of(new Bucket("bucket", "water", "sciencecore:water"));
        var actions = new MachineActions<>(blocks, START);
        var other = new MachineActions.Visitor(OTHER, false, 1, 5);
        var admin = new MachineActions.Visitor(OTHER, true, 1, 5);
        var owner = new MachineActions.Visitor(OWNER, false, 1, 5);

        assertThat(actions.fillBucket(other, buckets, pocket).isFailure()).isTrue();
        assertThat(actions.fillBucket(owner, buckets, pocket).isSuccess()).isTrue();
        assertThat(actions.fillBucket(admin, buckets, pocket).isSuccess()).isTrue();
        assertThat(readout().contents().amount()).isZero();
    }

    @Test
    void twoBucketFillsBetweenTicksCannotBothClaimTheSameCasings() {
        capacity(16_000_000);
        main(save(0));
        shape();
        BlockPos other = new BlockPos(33, 15, 31);
        load(other, true, save(0), OWNER, Face.NORTH);
        casing(new BlockPos(33, 15, 32), OWNER);
        casing(new BlockPos(33, 16, 31), OWNER);
        casing(new BlockPos(33, 16, 32), OWNER);
        var pocket = new TankBlocksTest.Pocket();
        pocket.giveNew("water");
        pocket.giveNew("water");
        var buckets = List.of(new Bucket("bucket", "water", "sciencecore:water"));

        assertThat(blocks.emptyBucket(START, buckets, pocket).isSuccess()).isTrue();
        assertThat(blocks.emptyBucket(other, buckets, pocket).isFailure()).isTrue();
        assertThat(blocks.readout(other).orElseThrow().contents().amount()).isZero();
    }

    @Test
    void severalPipeFacesShareOneStoreAndAConnectionBackToItKeepsEveryMillilitre() {
        capacity(16_000_000);
        main(save(5000));
        shape();
        BlockPos pipe = new BlockPos(30, 15, 31);
        var host = pipe(pipe);
        host.own.put(Face.EAST, START);
        host.own.put(Face.NORTH, START);
        blocks.setPipeFace(pipe, Face.EAST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        blocks.setPipeFace(
                pipe, Face.NORTH, PipeFace.of(FaceMode.PUSH, Filter.NONE).withPriority(9));

        assertThat(blocks.beside(pipe, Face.EAST, ContentKind.LIQUIDS))
                .isSameAs(blocks.beside(pipe, Face.NORTH, ContentKind.LIQUIDS));
        runPipes();
        assertThat(readout().contents().amount()).isEqualTo(5000);

        BlockPos receiver = new BlockPos(29, 15, 31);
        blocks.load(receiver, BlockKind.TANK, "technicalcore:tank", null, null, new PlacedBlocksTest.Host());
        host.own.put(Face.WEST, receiver);
        blocks.setPipeFace(pipe, Face.WEST, PipeFace.of(FaceMode.PUSH, Filter.NONE));
        runPipes();
        assertThat(readout().contents().amount()).isZero();
        assertThat(blocks.readout(receiver).orElseThrow().contents().amount()).isEqualTo(5000);

        host.own.put(Face.NORTH, PART);
        assertThat(blocks.beside(pipe, Face.NORTH, ContentKind.LIQUIDS)).isNull();
    }

    @Test
    void loadedMainCanDrainThroughAPipeButCannotRefillWithAnUnloadedCasing() {
        capacity(16_000_000);
        main(save(5000));
        shape();
        BlockPos pipe = new BlockPos(30, 15, 31);
        BlockPos ordinary = new BlockPos(29, 15, 31);
        blocks.load(ordinary, BlockKind.TANK, "technicalcore:tank", null, null, new PlacedBlocksTest.Host());
        var host = pipe(pipe);
        host.own.put(Face.EAST, START);
        host.own.put(Face.WEST, ordinary);
        world.unloaded.add(PART);
        blocks.setPipeFace(pipe, Face.EAST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        blocks.setPipeFace(pipe, Face.WEST, PipeFace.of(FaceMode.PUSH, Filter.NONE));
        runPipes();
        assertThat(readout().contents().amount()).isZero();

        blocks.setPipeFace(pipe, Face.EAST, PipeFace.of(FaceMode.PUSH, Filter.NONE));
        blocks.setPipeFace(pipe, Face.WEST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        runPipes();
        assertThat(readout().contents().amount()).isZero();
        assertThat(blocks.readout(ordinary).orElseThrow().contents().amount()).isEqualTo(5000);

        world.unloaded.remove(PART);
        runPipes();
        assertThat(readout().contents().amount()).isEqualTo(5000);
        assertThat(blocks.readout(ordinary).orElseThrow().contents().amount()).isZero();
    }

    @Test
    void forcedRemovalHandsOffOneFilledItemAndPlacementRestoresIt() {
        capacity(16_000_000);
        var liquid = new TankData("test:fuel", 123, 17);
        main(BigTankSave.FORMAT.write(new MachineBlock<>(MAIN, new Access(OWNER, false), new BigTankSave(liquid, 42))));
        SavedData item = blocks.remove(START).orElseThrow().item().orElseThrow();
        assertThat(blocks.remove(START)).isEmpty();
        var restarted =
                new PlacedBlocks<>("world", "", lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log);
        assertThat(restarted.remove(START)).isEmpty();
        restarted.load(START, BlockKind.BIG_TANK, MAIN, null, Face.WEST, new PlacedBlocksTest.Host());
        restarted.own(START, OTHER);
        SavedData placed = restarted.replace(START, BlockKind.BIG_TANK, MAIN, item);
        restarted.load(START, BlockKind.BIG_TANK, MAIN, placed, Face.WEST, new PlacedBlocksTest.Host());
        assertThat(restarted.access(START).owner()).isEqualTo(OTHER);
        var restored =
                BigTankSave.FORMAT.read(restarted.unload(START)).value().value().data();
        assertThat(restored.contents()).isEqualTo(liquid);
        assertThat(restored.completed()).isZero();
    }

    @Test
    void plainDropsAndUnloadingDoNotHandOffLiquid() {
        capacity(16_000_000);
        main(save(0));
        casing(PART, OWNER);
        assertThat(blocks.remove(PART).orElseThrow().item()).isEmpty();
        assertThat(blocks.remove(START).orElseThrow().item()).isEmpty();
        main(save(1));
        assertThat(BigTankSave.FORMAT
                        .read(blocks.unload(START))
                        .value()
                        .value()
                        .data()
                        .contents()
                        .amount())
                .isOne();
        assertThat(blocks.remove(START)).isEmpty();
    }

    @Test
    void forcedRemovalAndReplantingKeepUnreadableDataEvenWithoutATypeField() {
        capacity(16_000_000);
        var newer = new SavedData(22, Map.of("Amount", 123L, "Trusted", List.of()));
        main(newer);
        SavedData item = blocks.remove(START).orElseThrow().item().orElseThrow();
        assertThat(item).isEqualTo(newer);
        assertThat(blocks.remove(START)).isEmpty();
        main(null);
        SavedData placed = blocks.replace(START, BlockKind.BIG_TANK, MAIN, item);
        assertThat(placed).isEqualTo(newer);
        main(placed);
        assertThat(blocks.bigTankMayChange(START, world::cell)).isFalse();
        assertThat(blocks.unload(START)).isEqualTo(newer);
    }

    @Test
    void missingLiquidDiscardNeedsAnAdminAndConfirmationAndLeavesCasingUntouched() {
        capacity(16_000_000);
        main(save(123));
        casing(PART, OWNER);
        var actions = new MachineActions<>(blocks, START);
        var stranger = new MachineActions.Visitor(OTHER, false, 1, 5);
        var owner = new MachineActions.Visitor(OWNER, false, 1, 5);
        var admin = new MachineActions.Visitor(OTHER, true, 1, 5);
        var history = new ArrayList<String>();
        SavedData casingSave = blocks.unload(PART);
        load(PART, false, casingSave, null);

        assertThat(actions.prepareBigTankDiscard(stranger, id -> false).isFailure())
                .isTrue();
        assertThat(actions.prepareBigTankDiscard(owner, id -> false).isFailure())
                .isTrue();
        assertThat(actions.confirmBigTankDiscard(admin, id -> false, history::add)
                        .isFailure())
                .isTrue();
        assertThat(actions.prepareBigTankDiscard(admin, id -> false).isSuccess())
                .isTrue();
        assertThat(actions.confirmBigTankDiscard(owner, id -> false, history::add)
                        .isFailure())
                .isTrue();
        assertThat(history).isEmpty();
        assertThat(readout().contents().amount()).isEqualTo(123);
        assertThat(blocks.bigTankMayChange(PART, world::cell)).isFalse();

        assertThat(actions.prepareBigTankDiscard(admin, id -> false).isSuccess())
                .isTrue();
        assertThat(actions.confirmBigTankDiscard(admin, id -> false, history::add)
                        .isSuccess())
                .isTrue();
        assertThat(actions.confirmBigTankDiscard(admin, id -> false, history::add)
                        .isFailure())
                .isTrue();
        assertThat(history).containsExactly("sciencecore:water: 123 mL, 0 J/L");
        assertThat(blocks.bigTankMayChange(PART, world::cell)).isTrue();
        assertThat(blocks.unload(PART)).isEqualTo(casingSave);
        SavedData emptied = blocks.unload(START);
        main(emptied);
        assertThat(blocks.bigTankMayChange(START, world::cell)).isTrue();
        assertThat(readout().contents().amount()).isZero();
        assertThat(blocks.access(START).owner()).isEqualTo(OWNER);
    }

    @Test
    void aHealthyTankCannotBeDiscardedEvenIfItsLiquidWasMissingAtTheFirstClick() {
        capacity(16_000_000);
        main(save(123));
        var actions = new MachineActions<>(blocks, START);
        var admin = new MachineActions.Visitor(OTHER, true, 1, 5);
        var history = new ArrayList<String>();
        assertThat(actions.prepareBigTankDiscard(admin, "sciencecore:water"::equals)
                        .isFailure())
                .isTrue();
        assertThat(actions.prepareBigTankDiscard(admin, id -> false).isSuccess())
                .isTrue();
        assertThat(actions.confirmBigTankDiscard(admin, "sciencecore:water"::equals, history::add)
                        .isFailure())
                .isTrue();
        assertThat(history).isEmpty();
        assertThat(readout().contents().amount()).isEqualTo(123);
    }

    @Test
    void damagedAndNewerSavesStayIntactUntilAnAdminConfirmsWithWorkingHistory() {
        capacity(16_000_000);
        SavedData old = save(123);
        for (SavedData unreadable : List.of(old.with("Amount", "broken"), new SavedData(22, old.values()))) {
            main(unreadable);
            assertThat(blocks.unload(START)).isEqualTo(unreadable);
            main(unreadable);
            var actions = new MachineActions<>(blocks, START);
            var admin = new MachineActions.Visitor(OTHER, true, 1, 5);
            var history = new ArrayList<String>();
            assertThat(actions.view(admin).isSuccess()).isTrue();
            world.backupWorks = false;
            assertThat(actions.prepareBigTankDiscard(admin, id -> true).isSuccess())
                    .isTrue();
            assertThat(actions.confirmBigTankDiscard(admin, id -> true, history::add)
                            .isFailure())
                    .isTrue();
            assertThat(history).isEmpty();
            assertThat(blocks.unload(START)).isEqualTo(unreadable);
            main(unreadable);
            actions = new MachineActions<>(blocks, START);
            world.backupWorks = true;
            assertThat(actions.prepareBigTankDiscard(admin, id -> true).isSuccess())
                    .isTrue();
            assertThat(actions.confirmBigTankDiscard(admin, id -> true, entry -> false)
                            .isFailure())
                    .isTrue();
            assertThat(blocks.bigTankMayChange(START, world::cell)).isFalse();
            assertThat(actions.prepareBigTankDiscard(admin, id -> true).isSuccess())
                    .isTrue();
            assertThat(actions.confirmBigTankDiscard(admin, id -> true, history::add)
                            .isSuccess())
                    .isTrue();
            assertThat(history).containsExactly("unreadable save v" + unreadable.version());
            assertThat(world.backups).contains(unreadable);
            assertThat(blocks.bigTankMayChange(START, world::cell)).isTrue();
            SavedData emptied = blocks.unload(START);
            assertThat(emptied.version()).isEqualTo(old.version());
            main(emptied);
            assertThat(blocks.bigTankMayChange(START, world::cell)).isTrue();
            assertThat(readout().contents().amount()).isZero();
            blocks.unload(START);
        }
    }

    @Test
    void sixFeedingPipesReadTheShapeOnlyOnceInOneStepAndBucketsCheckFresh() {
        capacity(16_000_000);
        main(null);
        shape();
        for (int i = 0; i < 6; i++) {
            BlockPos feeder = new BlockPos(i * 2, 20, 0);
            BlockPos source = new BlockPos(i * 2, 21, 0);
            blocks.load(
                    source,
                    BlockKind.TANK,
                    OwnBlocks.TANK,
                    TankData.FORMAT.write(new MachineBlock<>(
                            OwnBlocks.TANK, Access.NOBODY, new TankData("sciencecore:water", 16_000_000))),
                    null,
                    new PlacedBlocksTest.Host());
            var host = pipe(feeder);
            host.own.put(Face.UP, source);
            host.own.put(Face.SOUTH, START);
            blocks.setPipeFace(feeder, Face.UP, PipeFace.of(FaceMode.PULL, Filter.NONE));
            blocks.setPipeFace(feeder, Face.SOUTH, PipeFace.of(FaceMode.PUSH, Filter.NONE));
        }
        blocks.step(1_000);
        blocks.step(1_000);
        long before = readout().contents().amount();
        world.shapeChecks = 0;
        blocks.step(1_000);
        int completeChecks = world.shapeChecks;
        long filled = readout().contents().amount();
        assertThat(filled).isEqualTo(before + 6_000_000);

        world.cells.remove(PART);
        var pocket = new TankBlocksTest.Pocket();
        pocket.giveNew("water");
        assertThat(blocks.emptyBucket(START, List.of(new Bucket("bucket", "water", "sciencecore:water")), pocket)
                        .isFailure())
                .isTrue();
        world.shapeChecks = 0;
        blocks.step(1_000);
        int incompleteChecks = world.shapeChecks;
        assertThat(readout().contents().amount()).isEqualTo(filled);
        assertThat(List.of(completeChecks, incompleteChecks)).containsExactly(1, 1);
    }

    @Test
    void aCasingRemovedDuringThePipePassStopsTheFillInThatSameStep() {
        capacity(16_000_000);
        main(null);
        shape();
        lists.pipes().add("test", "test:pipe", 0, () -> PipeType.carrying(ContentKind.LIQUIDS, 1_000_000));
        BlockPos feeder = new BlockPos(0, 20, 0);
        BlockPos source = new BlockPos(0, 21, 0);
        blocks.load(
                source,
                BlockKind.TANK,
                OwnBlocks.TANK,
                TankData.FORMAT.write(new MachineBlock<>(
                        OwnBlocks.TANK, Access.NOBODY, new TankData("sciencecore:water", 16_000_000))),
                null,
                new PlacedBlocksTest.Host());
        boolean[] breaking = {false};
        var host = new PlacedBlocksTest.Host() {
            @Override
            public BlockHost.Neighbour beside(Face face, Function<BlockPos, BlockHost.Tanks> asked) {
                if (breaking[0]) {
                    world.cells.remove(PART);
                    blocks.remove(PART);
                }
                return super.beside(face, asked);
            }
        };
        blocks.load(feeder, BlockKind.PIPE, "test:pipe", null, null, host);
        host.own.put(Face.UP, source);
        host.own.put(Face.SOUTH, START);
        blocks.setPipeFace(feeder, Face.UP, PipeFace.of(FaceMode.PULL, Filter.NONE));
        blocks.setPipeFace(feeder, Face.SOUTH, PipeFace.of(FaceMode.PUSH, Filter.NONE));
        blocks.step(1_000);
        blocks.step(1_000);
        long before = readout().contents().amount();
        assertThat(before).isPositive();

        breaking[0] = true;
        blocks.step(1_000);

        assertThat(readout().contents().amount()).isEqualTo(before);
    }

    @Test
    void anOldOrdinaryTankSaveAndFilledItemStillLoadIntoAnOrdinaryTank() {
        capacity(16_000_000);
        String type = "technicalcore:tank";
        var old = new SavedData(
                1, Map.of("Type", type, "Content", "sciencecore:water", "Amount", 123L, "Private", false));
        var host = new PlacedBlocksTest.Host();
        blocks.load(START, BlockKind.TANK, type, old, null, host);
        assertThat(readout().contents().amount()).isEqualTo(123);
        SavedData item = blocks.remove(START).orElseThrow().item().orElseThrow();
        assertThat(MachineItems.placed(TankData.FORMAT, item, OWNER)
                        .value()
                        .value()
                        .data())
                .isEqualTo(new TankData("sciencecore:water", 123));
    }

    private PlacedBlocksTest.Host pipe(BlockPos at) {
        lists.pipes().add("test", "test:pipe", 0, () -> PipeType.carrying(ContentKind.LIQUIDS, 1_000_000));
        var host = new PlacedBlocksTest.Host();
        blocks.load(at, BlockKind.PIPE, "test:pipe", null, null, host);
        return host;
    }

    private void runPipes() {
        for (int i = 0; i < 200; i++) {
            blocks.step(50);
        }
    }

    private Readout readout() {
        return blocks.readout(START).orElseThrow();
    }

    private void capacity(long amount) {
        lists.tanks().add("test", "technicalcore:tank", 0, () -> TankType.of(ContentKind.LIQUIDS, amount));
    }

    @Test
    void aFailedCopyOfAnUnreadableTankIsLogged() {
        capacity(16_000_000);
        main(new SavedData(22, Map.of("Amount", 123L)));
        world.backupWorks = false;
        var actions = new MachineActions<>(blocks, START);
        var admin = new MachineActions.Visitor(OTHER, true, 1, 5);
        actions.prepareBigTankDiscard(admin, id -> false);

        assertThat(actions.confirmBigTankDiscard(admin, id -> false, entry -> true)
                        .isFailure())
                .isTrue();

        assertThat(log.contains("Could not keep a copy")).isTrue();
    }

    @Test
    void aBlockSaveThatThrowsIsLoggedAndTriedAgain() {
        capacity(16_000_000);
        world.saveFails = true;
        casing(PART, OWNER);

        blocks.saveAll();

        assertThat(log.contains("Could not save " + CASING)).isTrue();
        assertThat(world.saves).isEmpty();
        world.saveFails = false;
        blocks.saveAll();
        assertThat(world.saves).hasSize(1);
    }

    private void main(SavedData saved) {
        load(START, true, saved, OWNER);
    }

    private void shape() {
        for (int x = 31; x <= 32; x++) {
            for (int y = 15; y <= 16; y++) {
                for (int z = 31; z <= 32; z++) {
                    BlockPos at = new BlockPos(x, y, z);
                    if (!at.equals(START)) {
                        casing(at, OWNER);
                    }
                }
            }
        }
    }

    private void casing(BlockPos at, PlayerId owner) {
        load(at, false, null, owner);
    }

    private void load(BlockPos at, boolean main, SavedData saved, PlayerId owner) {
        load(at, main, saved, owner, Face.WEST);
    }

    private void load(BlockPos at, boolean main, SavedData loadedSave, PlayerId owner, Face facing) {
        world.cells.put(at, main ? MAIN_ASSET : CASING_ASSET);
        blocks.load(
                at,
                BlockKind.valueOf(main ? "BIG_TANK" : "BIG_TANK_CASING"),
                main ? MAIN : CASING,
                loadedSave,
                facing,
                new PlacedBlocksTest.Host() {
                    @Override
                    public void save(SavedData data) {
                        if (world.saveFails) {
                            throw new IllegalStateException("disk full");
                        }
                        net.ofatech.technicalcore.infrastructure.platforms.hytale.block.HytaleSave.check(data);
                        world.saves.add(data);
                    }

                    @Override
                    public void keepUnreadableBigTankSave() throws IOException {
                        if (!world.backupWorks) {
                            throw new IOException("disk full");
                        }
                        world.backups.add(loadedSave);
                    }

                    @Override
                    public Ground ground() {
                        return world;
                    }
                });
        if (owner != null) {
            blocks.own(at, owner);
        }
    }

    private static SavedData save(long amount) {
        TankData liquid = amount == 0 ? TankData.EMPTY : new TankData("sciencecore:water", amount);
        return BigTankSave.FORMAT.write(new MachineBlock<>(MAIN, new Access(OWNER, false), new BigTankSave(liquid, 0)));
    }

    private static final class World implements Ground {
        private final Map<BlockPos, String> cells = new HashMap<>();
        private final Set<BlockPos> unloaded = new HashSet<>();
        private final List<SavedData> backups = new ArrayList<>();
        private boolean backupWorks = true;
        private boolean saveFails;
        private final List<SavedData> saves = new ArrayList<>();
        private int shapeChecks;

        @Override
        public Site.Cell cell(BlockPos at) {
            if (at.equals(PART)) {
                shapeChecks++;
            }
            return unloaded.contains(at) ? null : new Site.Cell(cells.getOrDefault(at, ""), at, Set.of(at));
        }

        @Override
        public long changes(BlockPos at) {
            return 0;
        }

        @Override
        public long claimChanges() {
            return 0;
        }

        @Override
        public Site.Land land(PlayerId owner, BlockPos at) {
            return Site.Land.ALLOWED;
        }

        @Override
        public Site.Land use(PlayerId player, BlockPos at) {
            return Site.Land.ALLOWED;
        }
    }
}
