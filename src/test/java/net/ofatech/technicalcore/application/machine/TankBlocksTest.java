package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.MachineActions.Purse;
import net.ofatech.technicalcore.application.machine.MachineActions.Visitor;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.Bucket;
import net.ofatech.technicalcore.domain.liquid.ContentEnergy;
import net.ofatech.technicalcore.domain.liquid.Contents;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.Container;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeSave;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** A tank at x = 0, a pipe at 1 that pulls from it and pushes into what is at 2. */
class TankBlocksTest {

    private static final String TANK = "test:tank";
    private static final String WATER = "sciencecore:water";
    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 1));
    private static final PlayerId STRANGER = PlayerId.of(new UUID(2, 2));
    private static final Visitor NEAR_OWNER = new Visitor(OWNER, false, 2, 5);
    private static final List<Bucket> BUCKETS =
            List.of(new Bucket("bucket", "bucket_oil", "test:oil"), new Bucket("bucket", "bucket_water", WATER));

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
    private final Pocket pocket = new Pocket();

    TankBlocksTest() {
        lists.tanks().add("test", TANK, 0, () -> TankType.of(ContentKind.LIQUIDS, 16_000_000));
        lists.pipes()
                .add(
                        "test",
                        "test:pipe",
                        0,
                        () -> PipeType.carrying(ContentKind.ITEMS, 8).and(ContentKind.LIQUIDS, 1_000_000));
    }

    @Test
    void aPipeMovesAThousandLitresPerSecond() {
        load(0, water(5_000_000));
        load(2, null);
        pipe(Filter.NONE);

        run(2_000);
        assertThat(millilitres(2)).isEqualTo(2_000_000);
        run(10_000);
        assertThat(millilitres(0)).isZero();
        assertThat(millilitres(2)).isEqualTo(5_000_000);
        assertThat(contents(0).content()).isNull();
    }

    @Test
    void aFilterCanNameTheLiquid() {
        load(0, water(5_000_000));
        load(2, null);
        pipe(Filter.of(List.of(WATER), true));
        run(20_000);
        assertThat(millilitres(2)).isZero();

        blocks.setPipeFace(at(1), Face.WEST, PipeFace.of(FaceMode.PULL, Filter.of(List.of(WATER), false)));
        run(20_000);
        assertThat(millilitres(2)).isEqualTo(5_000_000);
    }

    @Test
    void liquidsNeverGoIntoAChestAndItemsNeverIntoATank() {
        Chest chest = new Chest();
        load(0, water(5_000_000));
        Host pipe = pipe(Filter.NONE);
        pipe.own.remove(Face.EAST);
        pipe.beside.put(Face.EAST, chest);
        run(20_000);
        assertThat(millilitres(0)).isEqualTo(5_000_000);

        blocks.setPipeFace(at(1), Face.WEST, PipeFace.of(FaceMode.PUSH, Filter.NONE));
        blocks.setPipeFace(at(1), Face.EAST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        run(20_000);
        assertThat(blocks.problems()).isEmpty();
        assertThat(chest.moves).isZero();
    }

    @Test
    void gasMovesBetweenGasTanksAndNeverIntoALiquidTank() {
        lists.tanks().add("test", "test:gas", 0, () -> TankType.of(ContentKind.GASES, 16_000_000));
        lists.pipes().add("test", "test:gaspipe", 0, () -> PipeType.carrying(ContentKind.GASES, 500_000));
        load(0, "test:gas", gas(2_000_000));
        load(2, "test:gas", null);
        Host liquid = pipeAt(1, "test:gaspipe");
        liquid.own.put(Face.WEST, at(0));
        liquid.own.put(Face.EAST, at(2));
        blocks.setPipeFace(at(1), Face.WEST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        blocks.setPipeFace(at(1), Face.EAST, PipeFace.of(FaceMode.PUSH, Filter.NONE));

        run(2_000);
        assertThat(millilitres(2)).isEqualTo(1_000_000);
        assertThat(contents(2).kind()).isEqualTo(ContentKind.GASES);

        load(4, TANK, null);
        liquid.own.put(Face.EAST, at(4));
        run(20_000);
        assertThat(millilitres(0)).isEqualTo(1_000_000);
        assertThat(millilitres(4)).isZero();
    }

    @Test
    void aPipeMovesOnlyTheKindsItNames() {
        lists.pipes().add("test", "test:itempipe", 0, () -> PipeType.carrying(ContentKind.ITEMS, 8));
        load(0, water(5_000_000));
        load(2, null);
        Host pipe = pipeAt(1, "test:itempipe");
        pipe.own.put(Face.WEST, at(0));
        pipe.own.put(Face.EAST, at(2));
        blocks.setPipeFace(at(1), Face.WEST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        blocks.setPipeFace(at(1), Face.EAST, PipeFace.of(FaceMode.PUSH, Filter.NONE));

        run(20_000);

        assertThat(millilitres(0)).isEqualTo(5_000_000);
        assertThat(blocks.problems()).isEmpty();
    }

    @Test
    void aBucketNeverGoesIntoOrOutOfAGasTank() {
        lists.tanks().add("test", "test:gas", 0, () -> TankType.of(ContentKind.GASES, 16_000_000));
        load(0, "test:gas", null);
        load(2, "test:gas", gas(2_000_000));
        pocket.items.addAll(List.of("bucket_water", "bucket"));

        assertThat(blocks.emptyBucket(at(0), BUCKETS, pocket).isSuccess()).isFalse();
        assertThat(blocks.fillBucket(at(2), BUCKETS, pocket).isSuccess()).isFalse();
        assertThat(pocket.items).containsExactly("bucket_water", "bucket");
        assertThat(millilitres(0)).isZero();
        assertThat(millilitres(2)).isEqualTo(2_000_000);
    }

    private static SavedData gas(long grams) {
        return TankData.FORMAT.write(new MachineBlock<>("test:gas", Access.NOBODY, new TankData(WATER, grams)));
    }

    @Test
    void steamKeepsItsEnergyValueUntilTheServerRestarts() {
        Subscription ours = steamAt(2_000);
        steamTank();
        load(0, "test:gas", steam(1_000, 0));
        run(50);
        ours.close();
        steamAt(9_000);
        run(50);

        assertThat(lists.energyValue(STEAM)).isEqualTo(2_000);
        assertThat(millilitres(0)).isEqualTo(1_000);
    }

    @Test
    void storedSteamNeverHoldsMoreEnergyAfterARestartWithAnotherValue() {
        steamAt(4_000);
        steamTank();
        load(0, "test:gas", steam(1_000, 2_000));
        load(1, "test:gas", steam(1_001, 8_000));
        load(2, "test:gas", steam(1, 2_000));
        load(3, "test:gas", steam(7, 4_000));

        assertThat(millilitres(0)).isEqualTo(500);
        assertThat(millilitres(1)).isEqualTo(1_001);
        assertThat(millilitres(2)).isZero();
        assertThat(millilitres(3)).isEqualTo(7);
        assertThat(TankData.FORMAT.read(blocks.unload(at(1))).value().value().data())
                .isEqualTo(new TankData(STEAM, 1_001, 4_000));
    }

    @Test
    void steamNoModPricesKeepsTheValueItWasStoredWithAlsoInAnotherTank() {
        steamTank();
        lists.pipes().add("test", "test:gaspipe", 0, () -> PipeType.carrying(ContentKind.GASES, 500_000));
        load(0, "test:gas", steam(1_000, 2_000));
        load(2, "test:gas", null);
        Host pipe = new Host();
        blocks.load(at(1), BlockKind.PIPE, "test:gaspipe", null, null, pipe);
        pipe.own.put(Face.WEST, at(0));
        pipe.own.put(Face.EAST, at(2));
        blocks.setPipeFace(at(1), Face.WEST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        blocks.setPipeFace(at(1), Face.EAST, PipeFace.of(FaceMode.PUSH, Filter.NONE));

        run(5_000);

        assertThat(TankData.FORMAT.read(blocks.unload(at(2))).value().value().data())
                .isEqualTo(new TankData(STEAM, 1_000, 2_000));
    }

    @Test
    void steamWithoutAValueNeverGetsOne() {
        steamAt(2_000);
        steamTank();
        load(0, "test:gas", steam(1_000, 0));
        run(50);

        assertThat(TankData.FORMAT.read(blocks.unload(at(0))).value().value().data())
                .isEqualTo(new TankData(STEAM, 1_000, 0));
    }

    @Test
    void mixingInSteamWithoutAValueNeverRaisesTheTotal() {
        steamAt(2_000);
        steamTank();
        lists.pipes().add("test", "test:gaspipe", 0, () -> PipeType.carrying(ContentKind.GASES, 500_000));
        load(0, "test:gas", steam(1_000, 0));
        load(2, "test:gas", steam(1_000, 2_000));
        Host pipe = new Host();
        blocks.load(at(1), BlockKind.PIPE, "test:gaspipe", null, null, pipe);
        pipe.own.put(Face.WEST, at(0));
        pipe.own.put(Face.EAST, at(2));
        blocks.setPipeFace(at(1), Face.WEST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        blocks.setPipeFace(at(1), Face.EAST, PipeFace.of(FaceMode.PUSH, Filter.NONE));
        run(5_000);

        TankData mixed =
                TankData.FORMAT.read(blocks.unload(at(2))).value().value().data();
        assertThat(mixed.amount()).isEqualTo(2_000);
        assertThat(mixed.worth()).isZero();
    }

    @Test
    void aBucketNeverTouchesALiquidThatCarriesEnergy() {
        lists.contentEnergies().add("test", WATER, 0, () -> ContentEnergy.of(5));
        load(0, water(5_000_000));
        load(2, null);
        pocket.items.addAll(List.of("bucket_water", "bucket"));

        assertThat(refusal(blocks.emptyBucket(at(2), BUCKETS, pocket))).isEqualTo("Machine.EnergyBucket");
        assertThat(refusal(blocks.fillBucket(at(0), BUCKETS, pocket))).isEqualTo("Machine.EnergyBucket");
        assertThat(pocket.items).containsExactly("bucket_water", "bucket");
        assertThat(millilitres(0)).isEqualTo(5_000_000);
        assertThat(millilitres(2)).isZero();
    }

    @Test
    void aTankWhoseTypeWasRenamedIsTakenOverWithItsOwner() {
        SavedData old =
                TankData.FORMAT.write(new MachineBlock<>("test:old", new Access(OWNER, true), new TankData(WATER, 5)));
        load(0, old);

        assertThat(blocks.readout(at(0)).orElseThrow().state()).isNotEqualTo(Readout.State.UNREADABLE);
        MachineBlock<TankData> now =
                TankData.FORMAT.read(blocks.unload(at(0))).value().value();
        assertThat(now.type()).isEqualTo("test:tank");
        assertThat(now.access()).isEqualTo(new Access(OWNER, true));
        assertThat(now.data().amount()).isEqualTo(5);
    }

    @Test
    void aPipeWhoseTypeWasRenamedIsTakenOverToo() {
        SavedData old =
                PipeSave.FORMAT.write(new MachineBlock<>("test:oldpipe", new Access(OWNER, true), PipeSave.NEW));
        blocks.load(at(1), BlockKind.PIPE, "test:pipe", old, null, new Host());

        assertThat(blocks.readout(at(1)).orElseThrow().state()).isNotEqualTo(Readout.State.UNREADABLE);
        MachineBlock<PipeSave> now =
                PipeSave.FORMAT.read(blocks.unload(at(1))).value().value();
        assertThat(now.type()).isEqualTo("test:pipe");
        assertThat(now.access()).isEqualTo(new Access(OWNER, true));
    }

    private static final String STEAM = "test:steam";

    private Subscription steamAt(long joules) {
        return lists.contentEnergies().add("test", STEAM, 0, () -> ContentEnergy.of(joules));
    }

    private void steamTank() {
        lists.tanks().add("test", "test:gas", 0, () -> TankType.of(ContentKind.GASES, 16_000));
    }

    private static SavedData steam(long grams, long worth) {
        return TankData.FORMAT.write(new MachineBlock<>("test:gas", Access.NOBODY, new TankData(STEAM, grams, worth)));
    }

    @Test
    void twoTanksThatFeedEachOtherKeepEveryLitre() {
        load(0, water(5_000_000));
        load(2, null);
        pipe(Filter.NONE);
        Host back = new Host();
        back.own.put(Face.WEST, at(2));
        back.own.put(Face.UP, at(0));
        blocks.load(at(3), BlockKind.PIPE, "test:pipe", null, Face.UP, back);
        blocks.setPipeFace(at(3), Face.WEST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        blocks.setPipeFace(at(3), Face.UP, PipeFace.of(FaceMode.PUSH, Filter.NONE));

        int returns = 0;
        for (int i = 0; i < 1_000; i++) {
            long before = millilitres(2);
            blocks.step(50);
            assertThat(millilitres(0) + millilitres(2)).isEqualTo(5_000_000);
            returns += millilitres(2) < before ? 1 : 0;
        }
        assertThat(returns).isGreaterThan(10);
    }

    @Test
    void aPrivateTankAndAClosedFaceStopPipes() {
        load(0, water(5_000_000));
        load(2, null);
        pipe(Filter.NONE);
        blocks.own(at(0), OWNER);
        blocks.own(at(1), STRANGER);
        blocks.setPrivate(at(0), true);
        run(20_000);
        assertThat(millilitres(2)).isZero();

        blocks.setPrivate(at(0), false);
        assertThat(blocks.setFace(at(0), Face.EAST, false)).isTrue();
        run(20_000);
        assertThat(millilitres(2)).isZero();

        blocks.setFace(at(0), Face.EAST, true);
        run(20_000);
        assertThat(millilitres(2)).isEqualTo(5_000_000);
    }

    @Test
    void theItemOfABrokenTankKeepsItsLiquid() {
        load(0, water(5_000_000));
        blocks.own(at(0), OWNER);

        SavedData item = blocks.remove(at(0)).orElseThrow().item().orElseThrow();
        load(0, null);
        blocks.own(at(0), STRANGER);
        load(0, blocks.replace(at(0), BlockKind.TANK, TANK, item));

        assertThat(contents(0)).isEqualTo(new Contents(ContentKind.LIQUIDS, WATER, 5_000_000, 16_000_000, "", 1));
        assertThat(blocks.access(at(0))).isEqualTo(new Access(STRANGER, false));
        load(2, null);
        assertThat(blocks.remove(at(2)).orElseThrow().item()).isEmpty();
    }

    /** A world saved before the materials moved to ScienceCore. */
    @Test
    void aTankSavedWithAnOldWaterIdKeepsItAndNeverMixesIt() {
        TankData old = new TankData("controlcore:water", 3_000_000);
        load(0, TankData.FORMAT.write(new MachineBlock<>(TANK, Access.NOBODY, old)));
        load(2, water(1_000_000));
        blocks.own(at(0), OWNER);
        pocket.items.addAll(List.of("bucket_water", "bucket"));
        pipe(Filter.NONE);
        run(20_000);

        assertThat(actions().emptyBucket(NEAR_OWNER, BUCKETS, pocket).isFailure())
                .isTrue();
        assertThat(actions().fillBucket(NEAR_OWNER, BUCKETS, pocket).isFailure())
                .isTrue();
        assertThat(contents(0).content()).isEqualTo("controlcore:water");
        assertThat(millilitres(0)).isEqualTo(3_000_000);
        assertThat(millilitres(2)).isEqualTo(1_000_000);
        assertThat(blocks.problems()).isEmpty();

        SavedData item = blocks.remove(at(0)).orElseThrow().item().orElseThrow();
        assertThat(TankData.FORMAT.read(item).value().value().data()).isEqualTo(old);
    }

    @Test
    void aTankNoModAddsKeepsWhatItSaved() {
        SavedData saved =
                TankData.FORMAT.write(new MachineBlock<>("gone:tank", Access.NOBODY, new TankData("gone:goo", 7)));
        blocks.load(at(0), BlockKind.TANK, "gone:tank", saved, Face.UP, new Host());

        assertThat(blocks.readout(at(0)).orElseThrow().state()).isEqualTo(Readout.State.TYPE_MISSING);
        assertThat(actions().emptyBucket(NEAR_OWNER, BUCKETS, pocket).error().code())
                .isEqualTo("Machine.NotOwner");
        assertThat(blocks.unload(at(0))).isEqualTo(saved);
    }

    @Test
    void bucketsFillATankAndATankFillsBuckets() {
        Host host = load(0, null);
        blocks.own(at(0), OWNER);
        pocket.items.addAll(List.of("stone", "bucket_water"));
        int saves = host.saves;

        assertThat(actions().emptyBucket(NEAR_OWNER, BUCKETS, pocket).isSuccess())
                .isTrue();
        assertThat(pocket.items).containsExactly("stone", "bucket");
        assertThat(contents(0)).isEqualTo(new Contents(ContentKind.LIQUIDS, WATER, 1_000_000, 16_000_000, "", 1));
        assertThat(host.saves).isEqualTo(saves + 1);

        assertThat(actions().fillBucket(NEAR_OWNER, BUCKETS, pocket).isSuccess())
                .isTrue();
        assertThat(pocket.items).containsExactly("stone", "bucket_water");
        assertThat(contents(0)).isEqualTo(new Contents(ContentKind.LIQUIDS, null, 0, 16_000_000, "", 1));
    }

    @Test
    void aBucketThatDoesNotFitStaysWithThePlayer() {
        load(0, water(15_001_000));
        blocks.own(at(0), OWNER);
        pocket.items.addAll(List.of("bucket_water", "bucket_oil"));
        assertThat(refusal(actions().emptyBucket(NEAR_OWNER, BUCKETS, pocket))).isEqualTo("Machine.TankFull");

        blocks.remove(at(0));
        load(0, water(999_000));
        blocks.own(at(0), OWNER);
        assertThat(refusal(actions().fillBucket(NEAR_OWNER, BUCKETS, pocket))).isEqualTo("Machine.TankLow");

        pocket.items.remove("bucket_water");
        assertThat(refusal(actions().emptyBucket(NEAR_OWNER, BUCKETS, pocket))).isEqualTo("Machine.NoFullBucket");
        assertThat(pocket.items).containsExactly("bucket_oil");
        assertThat(millilitres(0)).isEqualTo(999_000);
    }

    @Test
    void fillingNeedsAnEmptyBucket() {
        load(0, water(5_000_000));
        blocks.own(at(0), OWNER);
        pocket.items.add("bucket_oil");

        assertThat(refusal(actions().fillBucket(NEAR_OWNER, BUCKETS, pocket))).isEqualTo("Machine.NoEmptyBucket");
        assertThat(millilitres(0)).isEqualTo(5_000_000);
    }

    @Test
    void onlyWhoMayChangeATankUsesBucketsOnItAndOnlyOnATank() {
        load(0, water(5_000_000));
        blocks.own(at(0), OWNER);
        pocket.items.addAll(List.of("bucket", "bucket_water"));
        for (Visitor visitor : List.of(new Visitor(STRANGER, false, 2, 5), new Visitor(OWNER, false, 5.1, 5))) {
            assertThat(actions().emptyBucket(visitor, BUCKETS, pocket).isFailure())
                    .isTrue();
            assertThat(actions().fillBucket(visitor, BUCKETS, pocket).isFailure())
                    .isTrue();
        }
        assertThat(millilitres(0)).isEqualTo(5_000_000);
        assertThat(pocket.items).containsExactly("bucket", "bucket_water");

        pipe(Filter.NONE);
        blocks.own(at(1), OWNER);
        MachineActions<String> pipe = new MachineActions<>(blocks, at(1));
        assertThat(refusal(pipe.emptyBucket(NEAR_OWNER, BUCKETS, pocket))).isEqualTo("Machine.NoTank");
        assertThat(blocks.readout(at(1)).orElseThrow().contents()).isNull();
    }

    private static String refusal(Result<Void> result) {
        return result.error().code();
    }

    private MachineActions<String> actions() {
        return new MachineActions<>(blocks, at(0));
    }

    private Host load(int x, SavedData saved) {
        Host host = new Host();
        blocks.load(at(x), BlockKind.TANK, TANK, saved, Face.UP, host);
        return host;
    }

    private Host load(int x, String type, SavedData saved) {
        Host host = new Host();
        blocks.load(at(x), BlockKind.TANK, type, saved, Face.UP, host);
        return host;
    }

    private Host pipeAt(int x, String pipeType) {
        Host host = new Host();
        blocks.load(at(x), BlockKind.PIPE, pipeType, null, Face.UP, host);
        return host;
    }

    private Host pipe(Filter pull) {
        Host host = new Host();
        host.own.put(Face.WEST, at(0));
        host.own.put(Face.EAST, at(2));
        blocks.load(at(1), BlockKind.PIPE, "test:pipe", null, Face.UP, host);
        blocks.setPipeFace(at(1), Face.WEST, PipeFace.of(FaceMode.PULL, pull));
        blocks.setPipeFace(at(1), Face.EAST, PipeFace.of(FaceMode.PUSH, Filter.NONE));
        return host;
    }

    private Contents contents(int x) {
        return blocks.readout(at(x)).orElseThrow().contents();
    }

    private long millilitres(int x) {
        return contents(x).amount();
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private static SavedData water(long millilitres) {
        return TankData.FORMAT.write(new MachineBlock<>(TANK, Access.NOBODY, new TankData(WATER, millilitres)));
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    /** Would accept anything. */
    private static final class Chest implements Container {
        private int moves;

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
            return 1;
        }

        @Override
        public String offered(int slot) {
            return "stone";
        }

        @Override
        public long move(int slot, long most, Container into) {
            moves++;
            return 1;
        }
    }

    private static final class Pocket implements Purse<String> {
        private final List<String> items = new ArrayList<>();

        @Override
        public Optional<List<String>> take(Map<String, Integer> wanted) {
            String item = wanted.keySet().iterator().next();
            assertThat(wanted).isEqualTo(Map.of(item, 1));
            return items.remove(item) ? Optional.of(Arrays.asList(item)) : Optional.empty();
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

    @Test
    void liquidLinesCutJoinedAndUnloadedNeverMakeOrLoseALitre() {
        int moved = 0;
        for (long seed = 1; seed <= 100; seed++) {
            Random random = new Random(seed);
            PlacedBlocks<String> world =
                    new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
            Host[] hosts = new Host[7];
            SavedData[] away = new SavedData[7];
            long total = 0;
            for (int x = 0; x < 7; x++) {
                hosts[x] = new Host();
                if (x % 2 == 0) {
                    long amount = random.nextInt(4) * 1_000_000L;
                    total += amount;
                    world.load(at(x), BlockKind.TANK, TANK, amount == 0 ? null : water(amount), Face.UP, hosts[x]);
                } else {
                    liquidPipe(world, hosts[x], x, random);
                }
            }
            for (int step = 1; step <= 200; step++) {
                int x = random.nextInt(7);
                boolean tank = x % 2 == 0;
                BlockKind kind = tank ? BlockKind.TANK : BlockKind.PIPE;
                String type = tank ? TANK : "test:pipe";
                if (away[x] != null) {
                    hosts[x] = reloaded(hosts[x]);
                    world.load(at(x), kind, type, away[x], Face.UP, hosts[x]);
                    away[x] = null;
                } else if (random.nextInt(3) == 0) {
                    SavedData data = world.unload(at(x));
                    away[x] = data == null ? hosts[x].saved : data;
                } else if (random.nextInt(4) == 0) {
                    // Cut: the block is broken, and put back with what its item keeps.
                    var item = world.remove(at(x)).orElseThrow().item();
                    hosts[x] = reloaded(hosts[x]);
                    if (tank) {
                        SavedData placed = item.map(kept -> world.replace(at(x), kind, type, kept))
                                .orElse(null);
                        world.load(at(x), kind, type, placed, Face.UP, hosts[x]);
                    } else {
                        liquidPipe(world, hosts[x], x, random);
                    }
                }
                long before = away[2] == null
                        ? world.readout(at(2)).orElseThrow().contents().amount()
                        : -1;
                world.step(1 + random.nextInt(500));
                long now = 0;
                for (int tankAt = 0; tankAt < 7; tankAt += 2) {
                    now += away[tankAt] == null
                            ? world.readout(at(tankAt)).orElseThrow().contents().amount()
                            : TankData.FORMAT
                                    .read(away[tankAt])
                                    .value()
                                    .value()
                                    .data()
                                    .amount();
                }
                assertThat(now).as("seed %s, step %s", seed, step).isEqualTo(total);
                if (before >= 0 && world.readout(at(2)).orElseThrow().contents().amount() != before) {
                    moved++;
                }
            }
            assertThat(world.problems()).as("seed %s", seed).isEmpty();
        }
        assertThat(moved).isGreaterThan(500);
    }

    private static Host reloaded(Host old) {
        Host host = new Host();
        host.own.putAll(old.own);
        host.saved = old.saved;
        return host;
    }

    private void liquidPipe(PlacedBlocks<String> world, Host host, int x, Random random) {
        host.own.put(Face.WEST, at(x - 1));
        host.own.put(Face.EAST, at(x + 1));
        world.load(at(x), BlockKind.PIPE, "test:pipe", null, Face.UP, host);
        for (Face face : List.of(Face.WEST, Face.EAST)) {
            FaceMode mode = random.nextBoolean() ? FaceMode.PULL : FaceMode.PUSH;
            world.setPipeFace(at(x), face, PipeFace.of(mode, Filter.NONE));
        }
    }

    @Test
    void replacingOrOutrankingTheValueOfSteamChangesNothingUntilARestart() {
        steamAt(2_000);
        steamTank();
        load(0, "test:gas", steam(1_000, 2_000));
        run(50);
        steamAt(9_000);
        lists.contentEnergies().add("other", STEAM, 10, () -> ContentEnergy.of(7_000));
        run(50);

        assertThat(lists.energyValue(STEAM)).isEqualTo(2_000);
        assertThat(millilitres(0)).isEqualTo(1_000);
    }
}
