package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.CableData;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.ContentEnergy;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.rotation.ConverterData;
import net.ofatech.technicalcore.domain.rotation.ConverterSave;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(30)
class BoilerTest {

    private static final String WATER = "sciencecore:water";
    private static final String STEAM = "technicalcore:steam";

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);

    BoilerTest() {
        lists.lines().add("test", "test:heatpipe", 0, () -> LineType.of(PowerKind.HEAT, 1_000, 10_000));
        lists.contentEnergies().add("test", STEAM, 0, () -> ContentEnergy.of(2_257));
        lists.converters()
                .add(
                        "test",
                        "test:boiler",
                        0,
                        () -> ConverterType.boiling(WATER, STEAM, 3_000, 120, 1_000_000, 2_000)
                                .kept(864));
        lists.converters()
                .add(
                        "test",
                        "test:engine",
                        0,
                        () -> ConverterType.expanding(STEAM, 1_000, 6_000, 10).kept(400));
    }

    @Test
    void aBoilerTurnsOneMillilitreIntoOneGramAndPaysForItInHeat() {
        hotPipe(500_000);
        boiler(water(1_000), TankData.EMPTY, 0);

        run(20_000);

        long pipe = readout(1).energy();
        ConverterSave save = saved(0);
        long grams = save.gas().amount();
        assertThat(grams).isPositive();
        assertThat(save.liquid().amount() + grams).isEqualTo(1_000);
        assertThat(save.gas().worth()).isEqualTo(2_257);
        assertThat(pipe + save.heat() + grams * 2_613).isEqualTo(500_000);
    }

    @Test
    void aBoilerSaysWhyItWaits() {
        hotPipe(80_000);
        boiler(water(1_000), TankData.EMPTY, 0);
        run(1_000);
        assertThat(readout(0).reason()).isEqualTo("technicalcore.boiler.tooCold");
        assertThat(readout(0).celsius()).isEqualTo(100);
        assertThat(readout(0).topCelsius()).isEqualTo(120);

        SavedData pipe = blocks.unload(at(1));
        assertThat(readout(0).reason()).isEqualTo("technicalcore.boiler.noHeat");
        load(1, BlockKind.LINE, "test:heatpipe", pipe);

        blocks.unload(at(0));
        boiler(TankData.EMPTY, TankData.EMPTY, 0);
        assertThat(readout(0).reason()).isEqualTo("technicalcore.boiler.noWater");

        blocks.unload(at(0));
        boiler(water(1), steam(2_000), 0);
        assertThat(readout(0).reason()).isEqualTo("technicalcore.boiler.full");
    }

    @Test
    void savingAndLoadingInTheMiddleLosesAndDoublesNothing() {
        hotPipe(900_000);
        boiler(water(1_000), TankData.EMPTY, 0);
        for (int i = 0; i < 40; i++) {
            run(150);
            SavedData data = blocks.unload(at(0));
            load(0, BlockKind.CONVERTER, "test:boiler", data);
        }

        ConverterSave save = saved(0);
        assertThat(save.liquid().amount() + save.gas().amount()).isEqualTo(1_000);
        assertThat(readout(1).energy() + save.heat() + save.gas().amount() * 2_613)
                .isEqualTo(900_000);
    }

    @Test
    void aBrokenBoilerKeepsWhatItHoldsInItsItem() {
        hotPipe(900_000);
        boiler(water(1_000), TankData.EMPTY, 0);
        run(5_000);
        ConverterSave before =
                ConverterSave.FORMAT.read(blocks.unload(at(0))).value().value().data();
        load(0, BlockKind.CONVERTER, "test:boiler", data("test:boiler", before));

        SavedData item = blocks.remove(at(0)).orElseThrow().item().orElseThrow();

        assertThat(ConverterSave.FORMAT.read(item).value().value().data()).isEqualTo(before);
    }

    /** A world saved before the materials moved to ScienceCore. */
    @Test
    void aBoilerHoldingAnOldWaterIdKeepsItAndSaysItIsTheWrongLiquid() {
        hotPipe(900_000);
        TankData old = new TankData("controlcore:water", 1_000);
        boiler(old, TankData.EMPTY, 0);

        run(5_000);

        assertThat(readout(0).reason()).isEqualTo("technicalcore.boiler.wrongLiquid");
        assertThat(blocks.problems()).isEmpty();
        SavedData item = blocks.remove(at(0)).orElseThrow().item().orElseThrow();
        assertThat(ConverterSave.FORMAT.read(item).value().value().data().liquid())
                .isEqualTo(old);
    }

    @Test
    void anEngineUsesSteamGramByGramAndKeepsTheRest() {
        load(0, BlockKind.CONVERTER, "test:engine", data("test:engine", engine(steam(100))));

        run(10_000);

        ConverterSave save = saved(0);
        long used = 100 - save.gas().amount();
        assertThat(used).isPositive();
        assertThat(save.data().energy() * 1_000 + save.data().thousandths())
                .isEqualTo((used * 2_257 - save.opened()) * 400);
    }

    @Test
    void anEngineSaysWhenItHasNoSteam() {
        load(0, BlockKind.CONVERTER, "test:engine", data("test:engine", engine(TankData.EMPTY)));
        run(1_000);
        assertThat(readout(0).reason()).isEqualTo("technicalcore.engine.noSteam");

        blocks.unload(at(0));
        load(0, BlockKind.CONVERTER, "test:engine", data("test:engine", engine(steam(2_000))));
        run(1_000);
        assertThat(readout(0).reason()).isEmpty();
    }

    @Test
    void aBoilerThatCannotWorkTakesNoHeat() {
        hotPipe(900_000);
        boiler(TankData.EMPTY, TankData.EMPTY, 0);
        run(2_000);
        blocks.unload(at(0));
        boiler(water(1_000), steam(2_000), 0);
        run(2_000);
        assertThat(readout(1).energy()).isEqualTo(900_000);

        blocks.unload(at(0));
        boiler(water(1_000), new TankData("test:other", 5), 0);
        run(2_000);
        assertThat(readout(1).energy()).isEqualTo(900_000);
        assertThat(readout(0).reason()).isEqualTo("technicalcore.boiler.wrongGas");
    }

    @Test
    void aBoilerNeverBoilsAnotherLiquid() {
        hotPipe(900_000);
        boiler(new TankData("test:oil", 1_000), TankData.EMPTY, 0);
        run(2_000);

        assertThat(readout(1).energy()).isEqualTo(900_000);
        assertThat(readout(0).reason()).isEqualTo("technicalcore.boiler.wrongLiquid");
        ConverterSave save = saved(0);
        assertThat(save.liquid()).isEqualTo(new TankData("test:oil", 1_000));
        assertThat(save.gas()).isEqualTo(TankData.EMPTY);
    }

    @Test
    void anEngineNeverRunsOnAnotherGas() {
        TankData other = new TankData("test:other", 100, 2_257);
        load(0, BlockKind.CONVERTER, "test:engine", data("test:engine", engine(other)));
        run(2_000);

        assertThat(readout(0).reason()).isEqualTo("technicalcore.engine.wrongContent");
        ConverterSave save = saved(0);
        assertThat(save.gas().amount()).isEqualTo(100);
        assertThat(save.data().energy()).isZero();
    }

    @Test
    void steamWithoutAValueGivesAnEngineNothing() {
        load(0, BlockKind.CONVERTER, "test:engine", data("test:engine", engine(new TankData(STEAM, 100))));
        run(10_000);

        ConverterSave save = saved(0);
        assertThat(save.data().energy()).isZero();
        assertThat(save.opened()).isZero();
        assertThat(save.gas().amount())
                .as("used up, so that it does not stay for ever")
                .isLessThan(100);
    }

    @Test
    void aBoilerPaysNoHeatIntoSteamThatLostItsValue() {
        hotPipe(900_000);
        boiler(water(1_000), new TankData(STEAM, 5), 0);
        run(2_000);

        assertThat(readout(1).energy()).isEqualTo(900_000);
        assertThat(readout(0).reason()).isEqualTo("technicalcore.boiler.noValue");
    }

    @Test
    void aBoilerWhoseEntryBecomesAPlainConverterKeepsItsContents() {
        boiler(water(1_000), steam(5), 7);
        Subscription plain = lists.converters().add("test", "test:boiler", 1, () -> ConverterType.of(1_000, 6_000, 60));
        run(100);

        assertThat(readout(0).state()).isEqualTo(Readout.State.UNREADABLE);
        assertThat(readout(0).reason()).isEqualTo("technicalcore.converter.shapeChanged");
        plain.close();
        run(100);
        ConverterSave save = saved(0);
        assertThat(save.liquid()).isEqualTo(water(1_000));
        assertThat(save.gas()).isEqualTo(steam(5));
        assertThat(save.heat()).isEqualTo(7);
    }

    @Test
    void aBoilerWhoseEntryBecomesAnEngineKeepsItsWater() {
        boiler(water(1_000), TankData.EMPTY, 0);
        lists.converters().add("test", "test:boiler", 1, () -> ConverterType.expanding(STEAM, 1_000, 6_000, 10));
        run(100);

        assertThat(readout(0).reason()).isEqualTo("technicalcore.converter.shapeChanged");
        SavedData kept = blocks.remove(at(0)).orElseThrow().item().orElseThrow();
        assertThat(ConverterSave.FORMAT.read(kept).value().value().data().liquid())
                .isEqualTo(water(1_000));
    }

    @Test
    void anEngineWhoseEntryBecomesAPlainConverterKeepsItsSteam() {
        load(0, BlockKind.CONVERTER, "test:engine", data("test:engine", engine(steam(100))));
        lists.converters().add("test", "test:engine", 1, () -> ConverterType.of(1_000, 6_000, 60));
        run(100);

        assertThat(readout(0).reason()).isEqualTo("technicalcore.converter.shapeChanged");
        assertThat(saved(0).gas()).isEqualTo(steam(100));
    }

    @Test
    void aValueAddedLaterIsSeen() {
        assertThat(lists.energyValue("test:late")).isZero();
        lists.contentEnergies().add("test", "test:late", 0, () -> ContentEnergy.of(5));

        assertThat(lists.energyValue("test:late")).isEqualTo(5);
    }

    @Test
    void onlyBlocksWhoseFacesCanChangeSayThatTheyCan() {
        hotPipe(900_000);
        boiler(water(1_000), TankData.EMPTY, 0);
        load(2, BlockKind.CONVERTER, "test:engine", data("test:engine", engine(steam(100))));

        for (int x : List.of(0, 1, 2)) {
            boolean can = readout(x).facesChange();
            assertThat(blocks.setFace(at(x), Face.UP, false)).as("at %s", x).isEqualTo(can);
        }
        assertThat(readout(0).facesChange()).isTrue();
        assertThat(readout(2).facesChange()).isFalse();
    }

    @Test
    void aBoilerThatBoilsAndAnEngineThatTurnsDoNotReadReady() {
        hotPipe(900_000);
        boiler(water(1_000), TankData.EMPTY, 0);
        place(new BlockPos(5, 0, 0), BlockKind.CONVERTER, "test:engine", Face.UP);
        blocks.remove(new BlockPos(5, 0, 0));
        load(2, BlockKind.CONVERTER, "test:engine", data("test:engine", engine(steam(1_000))));

        run(10_000);

        assertThat(readout(0).state()).isEqualTo(Readout.State.WORKING);
        assertThat(readout(2).state()).isEqualTo(Readout.State.TURNING);

        blocks.unload(at(0));
        boiler(water(1), steam(2_000), 0);
        run(1_000);
        assertThat(readout(0).state()).isEqualTo(Readout.State.NOT_NOW);
    }

    @Test
    void aBoilerBrokenAndPlacedAgainKeepsTheSameContentsAndBelongsToWhoPlacedIt() {
        ConverterSave full = new ConverterSave(false, new ConverterData(0, 0), water(900), steam(100), 2_000, 0);
        breakAndPlace("test:boiler", full, full);
    }

    @Test
    void anEngineBrokenAndPlacedAgainKeepsItsSteamAndLosesOnlyItsBuffer() {
        breakAndPlace(
                "test:engine",
                new ConverterSave(false, new ConverterData(500, 0), TankData.EMPTY, steam(100), 0, 2_000),
                new ConverterSave(false, new ConverterData(0, 0), TankData.EMPTY, steam(100), 0, 2_000));
    }

    private void breakAndPlace(String type, ConverterSave before, ConverterSave after) {
        PlayerId owner = new PlayerId(UUID.randomUUID());
        PlayerId stranger = new PlayerId(UUID.randomUUID());
        load(0, BlockKind.CONVERTER, type, data(type, before));
        blocks.own(at(0), owner);
        SavedData item = blocks.remove(at(0)).orElseThrow().item().orElseThrow();
        place(at(0), BlockKind.CONVERTER, type, Face.UP);
        blocks.own(at(0), stranger);
        load(0, BlockKind.CONVERTER, type, blocks.replace(at(0), BlockKind.CONVERTER, type, item));

        assertThat(blocks.access(at(0))).isEqualTo(new Access(stranger, false));
        assertThat(saved(0)).isEqualTo(after);
    }

    @Test
    void aBoilerWhoseGasNothingPricesSaysSo() {
        lists.converters()
                .add(
                        "test",
                        "test:odd",
                        0,
                        () -> ConverterType.boiling(WATER, "test:odd_gas", 3_000, 120, 1_000_000, 2_000));
        hotPipe(900_000);
        load(
                0,
                BlockKind.CONVERTER,
                "test:odd",
                data("test:odd", new ConverterSave(false, new ConverterData(0, 0), water(10), TankData.EMPTY, 0, 0)));
        run(2_000);

        assertThat(readout(1).energy()).isEqualTo(900_000);
        assertThat(readout(0).reason()).isEqualTo("technicalcore.boiler.noEnergy");
    }

    /** Heat, steam, shaft, cable and back into the same heat pipe, with restarts and one break. */
    @Test
    void theWholeChainInALoopNeverMakesEnergy() {
        lists.lines().add("test", "test:cable", 0, () -> LineType.of(PowerKind.ELECTRICITY, 5_000, 10_000));
        lists.converters().add("test", "test:heater", 0, () -> ConverterType.heating(2_000, 600));
        lists.converters().add("test", "test:dynamo", 0, () -> ConverterType.of(1_000, 6_000, 60));
        lists.pipes().add("test", "test:gaspipe", 0, () -> PipeType.carrying(ContentKind.GASES, 100));
        BlockPos engine = new BlockPos(3, 0, 0);
        BlockPos dynamo = new BlockPos(3, 1, 0);
        hotPipe(900_000);
        boiler(water(1_000), TankData.EMPTY, 0);
        place(new BlockPos(2, 1, 0), BlockKind.LINE, "test:cable", Face.UP);
        place(new BlockPos(2, 0, 0), BlockKind.CONVERTER, "test:heater", Face.UP);
        place(engine, BlockKind.CONVERTER, "test:engine", Face.UP);
        place(dynamo, BlockKind.CONVERTER, "test:dynamo", Face.DOWN);
        PlacedBlocksTest.Host pipe = new PlacedBlocksTest.Host();
        pipe.own.put(Face.WEST, at(0));
        pipe.own.put(Face.EAST, engine);
        blocks.load(at(10), BlockKind.PIPE, "test:gaspipe", null, Face.UP, pipe);
        blocks.setPipeFace(at(10), Face.WEST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        blocks.setPipeFace(at(10), Face.EAST, PipeFace.of(FaceMode.PUSH, Filter.NONE));

        long heated = 0;
        for (int round = 0; round < 200; round++) {
            run(500);
            SavedData boilerData = blocks.unload(at(0));
            SavedData engineData = blocks.unload(engine);
            ConverterSave boiler =
                    ConverterSave.FORMAT.read(boilerData).value().value().data();
            ConverterSave turning =
                    ConverterSave.FORMAT.read(engineData).value().value().data();
            long total = (boiler.gas().amount() + turning.gas().amount()) * 2_257
                    + boiler.heat()
                    + turning.opened()
                    + turning.data().energy();
            for (BlockPos pos : List.of(at(1), new BlockPos(2, 0, 0), new BlockPos(2, 1, 0), dynamo)) {
                total += blocks.readout(pos).orElseThrow().energy();
            }
            assertThat(total).as("round %s", round).isLessThanOrEqualTo(900_000);
            heated = Math.max(
                    heated, blocks.readout(new BlockPos(2, 1, 0)).orElseThrow().energy());
            load(0, BlockKind.CONVERTER, "test:boiler", boilerData);
            blocks.load(engine, BlockKind.CONVERTER, "test:engine", engineData, Face.UP, new PlacedBlocksTest.Host());
            if (round == 20) {
                SavedData item = blocks.remove(engine).orElseThrow().item().orElseThrow();
                place(engine, BlockKind.CONVERTER, "test:engine", Face.UP);
                blocks.load(
                        engine,
                        BlockKind.CONVERTER,
                        "test:engine",
                        blocks.replace(engine, BlockKind.CONVERTER, "test:engine", item),
                        Face.UP,
                        new PlacedBlocksTest.Host());
            }
        }

        assertThat(heated).as("power came round to the cable").isPositive();
        assertThat(saved(0).liquid().amount()).isLessThan(1_000);
    }

    private void place(BlockPos pos, BlockKind kind, String type, Face facing) {
        blocks.load(pos, kind, type, null, facing, new PlacedBlocksTest.Host());
    }

    private static ConverterSave engine(TankData steam) {
        return new ConverterSave(false, new ConverterData(0, 0), TankData.EMPTY, steam, 0, 0);
    }

    private void hotPipe(long joules) {
        load(
                1,
                BlockKind.LINE,
                "test:heatpipe",
                CableData.FORMAT.write(new CableData(joules, java.util.Set.of(), 1_000)));
    }

    private void boiler(TankData water, TankData steam, long joules) {
        load(
                0,
                BlockKind.CONVERTER,
                "test:boiler",
                data("test:boiler", new ConverterSave(false, new ConverterData(0, 0), water, steam, joules, 0)));
    }

    private static SavedData data(String type, ConverterSave save) {
        return ConverterSave.FORMAT.write(new MachineBlock<>(type, Access.NOBODY, save));
    }

    private static TankData water(long millilitres) {
        return new TankData(WATER, millilitres);
    }

    private static TankData steam(long grams) {
        return new TankData(STEAM, grams, 2_257);
    }

    private ConverterSave saved(int x) {
        SavedData data = blocks.unload(at(x));
        return ConverterSave.FORMAT.read(data).value().value().data();
    }

    private Readout readout(int x) {
        return blocks.readout(at(x)).orElseThrow();
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    private void load(int x, BlockKind kind, String type, SavedData saved) {
        blocks.load(at(x), kind, type, saved, Face.UP, new PlacedBlocksTest.Host());
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12})
    void randomRunsOfTheSteamLoopNeverMakeEnergy(long seed) {
        Random random = new Random(seed);
        lists.lines().add("test", "test:cable", 0, () -> LineType.of(PowerKind.ELECTRICITY, 5_000, 10_000));
        lists.converters().add("test", "test:heater", 0, () -> ConverterType.heating(2_000, 600));
        lists.converters().add("test", "test:dynamo", 0, () -> ConverterType.of(1_000, 6_000, 60));
        lists.pipes().add("test", "test:gaspipe", 0, () -> PipeType.carrying(ContentKind.GASES, 100));
        BlockPos engine = new BlockPos(3, 0, 0);
        BlockPos dynamo = new BlockPos(3, 1, 0);
        hotPipe(900_000);
        boiler(water(1_000), TankData.EMPTY, 0);
        place(new BlockPos(2, 1, 0), BlockKind.LINE, "test:cable", Face.UP);
        place(new BlockPos(2, 0, 0), BlockKind.CONVERTER, "test:heater", Face.UP);
        place(engine, BlockKind.CONVERTER, "test:engine", Face.UP);
        place(dynamo, BlockKind.CONVERTER, "test:dynamo", Face.DOWN);
        PlacedBlocksTest.Host pipe = new PlacedBlocksTest.Host();
        pipe.own.put(Face.WEST, at(0));
        pipe.own.put(Face.EAST, engine);
        blocks.load(at(10), BlockKind.PIPE, "test:gaspipe", null, Face.UP, pipe);
        blocks.setPipeFace(at(10), Face.WEST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        blocks.setPipeFace(at(10), Face.EAST, PipeFace.of(FaceMode.PUSH, Filter.NONE));

        long heated = 0;
        for (int round = 0; round < 100; round++) {
            run(50 * (1 + random.nextInt(30)));
            SavedData boilerData = blocks.unload(at(0));
            SavedData engineData = blocks.unload(engine);
            ConverterSave boiler =
                    ConverterSave.FORMAT.read(boilerData).value().value().data();
            ConverterSave turning =
                    ConverterSave.FORMAT.read(engineData).value().value().data();
            long total = (boiler.gas().amount() + turning.gas().amount()) * 2_257
                    + boiler.heat()
                    + turning.opened()
                    + turning.data().energy();
            for (BlockPos pos : List.of(at(1), new BlockPos(2, 0, 0), new BlockPos(2, 1, 0), dynamo)) {
                total += blocks.readout(pos).orElseThrow().energy();
            }
            assertThat(total).as("seed %s, round %s", seed, round).isLessThanOrEqualTo(900_000);
            heated = Math.max(
                    heated, blocks.readout(new BlockPos(2, 1, 0)).orElseThrow().energy());
            load(0, BlockKind.CONVERTER, "test:boiler", boilerData);
            blocks.load(engine, BlockKind.CONVERTER, "test:engine", engineData, Face.UP, new PlacedBlocksTest.Host());
            if (random.nextInt(10) == 0) {
                // An engine with nothing in it drops no item of its own.
                var item = blocks.remove(engine).orElseThrow().item();
                place(engine, BlockKind.CONVERTER, "test:engine", Face.UP);
                if (item.isPresent()) {
                    blocks.load(
                            engine,
                            BlockKind.CONVERTER,
                            "test:engine",
                            blocks.replace(engine, BlockKind.CONVERTER, "test:engine", item.get()),
                            Face.UP,
                            new PlacedBlocksTest.Host());
                }
            }
            if (random.nextInt(10) == 0) {
                BlockPos cable = new BlockPos(2, 1, 0);
                blocks.remove(cable);
                place(cable, BlockKind.LINE, "test:cable", Face.UP);
            }
        }
        assertThat(heated).as("seed %s: power came round to the cable", seed).isPositive();
    }
}
