package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.energy.CableData;
import net.ofatech.technicalcore.domain.energy.Device;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.event.DomainEvent;
import net.ofatech.technicalcore.domain.event.JobFinished;
import net.ofatech.technicalcore.domain.event.JobStarted;
import net.ofatech.technicalcore.domain.event.LinePaused;
import net.ofatech.technicalcore.domain.event.MachineStopped;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.liquid.ContentEnergy;
import net.ofatech.technicalcore.domain.liquid.Contents;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.GeneratorData;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Problem;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.Recipe;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.SideMode;
import net.ofatech.technicalcore.domain.machine.Slots;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.machine.TankLine;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.Container;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeSave;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.rotation.ConverterData;
import net.ofatech.technicalcore.domain.rotation.ConverterSave;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.Fuel;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.domain.rule.SourceRule;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import othermod.Foreign;

public class PlacedBlocksTest {

    private static final String CABLE = "test:cable";
    private static final String BATTERY = "test:battery";
    private static final String GENERATOR = "test:generator";
    private static final String FURNACE = "test:furnace";
    private static final String HIGH_HEAT = "test:high_heat_firebox";
    private static final String WATER = "sciencecore:water";
    private static final String STEAM = "sciencecore:steam";
    private static final PlayerId PLAYER = PlayerId.of(new UUID(1, 2));

    private final RecordingLog log = new RecordingLog();
    private final FakeClashes clashes = new FakeClashes();
    /** MJ per litre, as ScienceCore has it. */
    private final Map<String, Double> heating = new HashMap<>();

    private final AddonLists lists = new AddonLists(clashes, log, id -> java.util.Optional.ofNullable(heating.get(id)));
    private final DomainEventBus bus = new DomainEventBus(log);
    private final List<DomainEvent> events = new ArrayList<>();
    private final TextItems items = new TextItems();
    private PlacedBlocks<String> blocks = fresh();

    PlacedBlocksTest() {
        bus.subscribe(DomainEvent.class, events::add);
        lists.lines().add("test", CABLE, 0, () -> LineType.of(PowerKind.ELECTRICITY, 1_000, 10_000));
        lists.stores().add("test", BATTERY, 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 2_000));
        lists.sources()
                .add(
                        "test",
                        GENERATOR,
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 1_000).capacity(1_000));
        lists.machines()
                .add(
                        "test",
                        FURNACE,
                        0,
                        () -> MachineType.of("Furnace", List.of(MachineType.Tier.of(1_000, 500, Map.of())), 1));
        lists.sources()
                .add(
                        "test",
                        "test:engine",
                        0,
                        () -> SourceType.turning(1_000, 60).capacity(1_000));
        lists.converters().add("test", "test:converter", 0, () -> ConverterType.of(1_000, 1_000, 120));
        lists.upgrades().add("test", "test:speed", 0, () -> UpgradeType.of("speed", 100));
    }

    @Test
    void aGeneratorPowersAFurnaceThatSmeltsItsOre() {
        Host generator = load(0, BlockKind.SOURCE, GENERATOR, null);
        load(1, BlockKind.LINE, CABLE, null);
        Host furnace = load(2, BlockKind.MACHINE, FURNACE, null);
        generator.fuel = 1;
        furnace.inputs.add("ore");

        run(4_000);

        assertThat(furnace.outputs).containsExactly("bar");
        assertThat(furnace.inputs).isEmpty();
        assertThat(generator.fuel).isZero();
    }

    @Test
    void aHeatSourceWarmsItsPipesUpToItsTemperatureAndThenWaits() {
        heatParts(0);
        Host firebox = load(0, BlockKind.SOURCE, "test:firebox", null);
        load(1, BlockKind.LINE, "test:heatpipe", null);
        firebox.fuel = 100;

        run(30_000);
        long full = blocks.readout(at(1)).orElseThrow().energy();
        int left = firebox.fuel;
        run(30_000);

        // 100 degrees is 80 above the air, and the pipe needs 200 J for each.
        assertThat(full).isEqualTo(16_000);
        assertThat(blocks.readout(at(1)).orElseThrow().energy()).isEqualTo(16_000);
        assertThat(firebox.fuel).isEqualTo(left);
    }

    @Test
    void heatAndElectricityDoNotShareALine() {
        heatParts(0);
        load(0, BlockKind.SOURCE, "test:lava", null);
        load(1, BlockKind.LINE, "test:heatpipe", null);
        load(2, BlockKind.LINE, CABLE, null);
        load(3, BlockKind.STORE, BATTERY, null);

        run(10_000);

        assertThat(blocks.readout(at(1)).orElseThrow().energy()).isPositive();
        assertThat(blocks.readout(at(2)).orElseThrow().energy()).isZero();
        assertThat(blocks.readout(at(3)).orElseThrow().energy()).isZero();
    }

    @Test
    void aHeatPipeKeepsItsHeatWhenItsAreaLeavesAndLosesItToTheAirWhileThere() {
        heatParts(1_000);
        load(1, BlockKind.LINE, "test:heatpipe", heated(100_000));

        SavedData away = blocks.unload(at(1));
        run(10_000);
        load(1, BlockKind.LINE, "test:heatpipe", away);
        assertThat(blocks.readout(at(1)).orElseThrow().energy()).isEqualTo(100_000);

        run(1_000);
        assertThat(blocks.readout(at(1)).orElseThrow().energy()).isBetween(99_000L, 99_600L);
    }

    @Test
    void aBrokenOrClosedHeatPipeActsOnItsOwnLine() {
        heatParts(0);
        load(1, BlockKind.LINE, "test:heatpipe", heated(1_000));
        load(2, BlockKind.LINE, "test:heatpipe", heated(1_000));
        run(50);

        blocks.setFace(at(1), Face.EAST, false);
        run(50);
        assertThat(blocks.readout(at(1)).orElseThrow().energy()).isEqualTo(1_000);

        blocks.setFace(at(1), Face.EAST, true);
        run(50);
        blocks.remove(at(2));
        assertThat(blocks.readout(at(1)).orElseThrow().energy()).isEqualTo(1_000);
    }

    @Test
    void aHeatPipeThatComesBackTakingLessPerDegreeIsNoHotter() {
        heatParts(0);
        load(1, BlockKind.LINE, "test:heatpipe", heated(1_000));
        SavedData away = blocks.unload(at(1));
        lists.lines().add("test", "test:thinpipe", 0, () -> LineType.of(PowerKind.HEAT, 50, 10_000));

        load(1, BlockKind.LINE, "test:thinpipe", away);

        assertThat(blocks.readout(at(1)).orElseThrow().energy()).isEqualTo(250);
    }

    @Test
    void puttingAHeatPipeOverAHeatPipeKeepsTheHotterOneAndDoesNotAddThem() {
        SavedData hot = CableData.FORMAT.write(new CableData(3_000, Set.of(), 200));
        SavedData warm = CableData.FORMAT.write(new CableData(1_000, Set.of(), 200));

        for (SavedData result :
                List.of(PlacedBlocks.carry(BlockKind.LINE, hot, warm), PlacedBlocks.carry(BlockKind.LINE, warm, hot))) {
            assertThat(CableData.FORMAT.read(result).value().value().share()).isEqualTo(3_000);
        }
    }

    @Test
    void aHeatPipeShowsItsTemperatureAndNoFillLevel() {
        heatParts(0);
        load(1, BlockKind.LINE, "test:heatpipe", heated(16_000));
        assertThat(blocks.readout(at(1)).orElseThrow().capacity()).isZero();

        run(50);

        assertThat(blocks.readout(at(1)).orElseThrow().capacity()).isZero();
        assertThat(blocks.readout(at(1)).orElseThrow().celsius()).isEqualTo(100);
    }

    @Test
    void aHeatPipeThatChangesShapeKeepsItsHeat() {
        heatParts(0);
        load(1, BlockKind.LINE, "test:heatpipe", heated(3_000));
        load(2, BlockKind.LINE, "test:heatpipe", heated(3_000));
        run(50);

        load(1, BlockKind.LINE, "test:heatpipe", blocks.replace(at(1), BlockKind.LINE, "test:heatpipe", null));
        run(50);

        assertThat(blocks.readout(at(2)).orElseThrow().energy()).isEqualTo(6_000);
    }

    @Test
    void pipesOfTwoSizesEndAtOneTemperature() {
        heatParts(0);
        lists.lines().add("test", "test:bigpipe", 0, () -> LineType.of(PowerKind.HEAT, 600, 10_000));
        load(1, BlockKind.LINE, "test:heatpipe", heated(8_000));
        load(2, BlockKind.LINE, "test:bigpipe", null);

        run(50);

        assertThat(blocks.readout(at(1)).orElseThrow().energy()).isEqualTo(8_000);
        assertThat(CableData.FORMAT.read(blocks.unload(at(1))).value().value().share())
                .isEqualTo(2_000);
        assertThat(CableData.FORMAT.read(blocks.unload(at(2))).value().value().share())
                .isEqualTo(6_000);
    }

    @Test
    void aLineTypeThatChangesWhileItsPipeIsPlacedDoesNotHeatIt() {
        heatParts(0);
        var entry = lists.lines().add("test", "test:pipe", 0, () -> LineType.of(PowerKind.HEAT, 200, 10_000));
        load(1, BlockKind.LINE, "test:pipe", heated(1_000));
        run(50);

        entry.close();
        entry = lists.lines().add("test", "test:pipe", 0, () -> LineType.of(PowerKind.HEAT, 50, 10_000));
        run(50);
        assertThat(blocks.readout(at(1)).orElseThrow().energy()).isEqualTo(250);

        entry.close();
        lists.lines().add("test", "test:pipe", 0, () -> LineType.of(PowerKind.ELECTRICITY, 1_000, 10_000));
        run(50);
        assertThat(blocks.readout(at(1)).orElseThrow().energy()).isZero();
    }

    @Test
    void aFireboxWithNoPipeStopsBurningWhenFullAndKeepsItsFuel() {
        heatParts(0);
        Host firebox = load(0, BlockKind.SOURCE, "test:firebox", null);
        firebox.fuel = 100;
        run(30_000);
        int left = firebox.fuel;
        long full = blocks.readout(at(0)).orElseThrow().energy();

        SavedData away = blocks.unload(at(0));
        Host again = load(0, BlockKind.SOURCE, "test:firebox", away);
        again.fuel = left;
        run(30_000);

        assertThat(full).isEqualTo(3_000);
        assertThat(again.fuel).isEqualTo(left);
        assertThat(blocks.readout(at(0)).orElseThrow().energy()).isEqualTo(full);
        var broken = blocks.remove(at(0)).orElseThrow();
        assertThat(broken.toString()).contains("3000");
    }

    @Test
    void aHighHeatFireboxBurnsSolidFuelAndStopsAt1600C() {
        heatParts(0);
        Host highHeat = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        load(1, BlockKind.LINE, "test:heatpipe", null);
        highHeat.fuel = 100;

        run(200_000);

        assertThat(readout(1).celsius()).isEqualTo(1_600);
        assertThat(readout(0).topCelsius()).isEqualTo(1_600);
        int left = highHeat.fuel;
        assertThat(left).isLessThan(100);

        run(200_000);

        assertThat(highHeat.fuel).isEqualTo(left);
        assertThat(readout(1).celsius()).isEqualTo(1_600);
    }

    @Test
    void aHighHeatFireboxTakesNoLiquidFuel() {
        heatParts(0);
        Host highHeat = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        run(100);

        assertThat(readout(0).tanks()).isEmpty();
    }

    @Test
    void theOrdinaryFireboxStillStopsAtSixHundredC() {
        heatParts(0);
        lists.sources().add("test", "test:firebox_600", 0, () -> SourceType.heating(3_000, 600));
        Host firebox = load(0, BlockKind.SOURCE, "test:firebox_600", null);
        load(1, BlockKind.LINE, "test:heatpipe", null);
        firebox.fuel = 100;

        run(200_000);

        assertThat(readout(1).celsius()).isEqualTo(600);
        int left = firebox.fuel;
        run(200_000);

        assertThat(firebox.fuel).isEqualTo(left);
        assertThat(readout(1).celsius()).isEqualTo(600);
    }

    private void sixteenHundredParts() {
        heatParts(0);
        lists.contentEnergies().add("test", STEAM, 0, () -> ContentEnergy.of(2_257));
        lists.pipes().add("test", "test:gaspipe", 0, () -> PipeType.carrying(ContentKind.GASES, 1_000_000));
        lists.lines().add("test", "test:reinforced_heatpipe", 0, () -> LineType.of(PowerKind.HEAT, 800, 40_000));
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
        lists.converters()
                .add(
                        "test",
                        "test:turbine",
                        0,
                        () -> ConverterType.expanding(STEAM, 1_000, 1_200, 60).kept(500));
        lists.converters().add("test", "test:heater", 0, () -> ConverterType.heating(2_000, 600));
    }

    private static SavedData boilerData(long water, long steam) {
        return ConverterSave.FORMAT.write(new MachineBlock<>(
                "test:boiler",
                Access.NOBODY,
                new ConverterSave(
                        false,
                        new ConverterData(0, 0),
                        new TankData(WATER, water),
                        steam == 0 ? TankData.EMPTY : new TankData(STEAM, steam, 2_257),
                        0,
                        0)));
    }

    private static SavedData turnerData(String type, long steam) {
        return ConverterSave.FORMAT.write(new MachineBlock<>(
                type,
                Access.NOBODY,
                new ConverterSave(
                        false,
                        new ConverterData(0, 0),
                        TankData.EMPTY,
                        steam == 0 ? TankData.EMPTY : new TankData(STEAM, steam, 2_257),
                        0,
                        0)));
    }

    private ConverterSave savedConverter(int x) {
        SavedData data = blocks.unload(at(x));
        return ConverterSave.FORMAT.read(data).value().value().data();
    }

    @Test
    void aHeatPipeAndTheReinforcedHeatPipeReachSixteenHundred() {
        sixteenHundredParts();
        Host highHeat = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        highHeat.fuel = 200;
        load(1, BlockKind.LINE, "test:heatpipe", null);
        load(2, BlockKind.LINE, "test:reinforced_heatpipe", null);

        run(600_000);

        assertThat(readout(1).celsius()).isEqualTo(1_600);
        assertThat(readout(2).celsius()).isEqualTo(1_600);
        int left = highHeat.fuel;
        assertThat(left).isPositive();

        run(600_000);

        assertThat(readout(1).celsius()).isEqualTo(1_600);
        assertThat(readout(2).celsius()).isEqualTo(1_600);
        assertThat(highHeat.fuel).isEqualTo(left);
    }

    @Test
    void aBoilerBoilsOnASixteenHundredDegreeLine() {
        sixteenHundredParts();
        Host highHeat = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        highHeat.fuel = 100;
        load(1, BlockKind.LINE, "test:heatpipe", heated(316_000));
        load(2, BlockKind.CONVERTER, "test:boiler", boilerData(1_000, 0));

        assertThat(readout(1).celsius()).isEqualTo(1_600);

        run(100_000);

        assertThat(readout(2).state()).isEqualTo(Readout.State.WORKING);
        assertThat(savedConverter(2).gas().amount()).isPositive();
    }

    @Test
    void aSteamEngineTurnsWithSteamFromASixteenHundredDegreeBoiler() {
        sixteenHundredParts();
        Host highHeat = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        highHeat.fuel = 100;
        load(1, BlockKind.LINE, "test:heatpipe", heated(316_000));
        load(2, BlockKind.CONVERTER, "test:boiler", boilerData(2_000, 0));
        PlacedBlocksTest.Host pipe = new PlacedBlocksTest.Host();
        pipe.own.put(Face.WEST, at(2));
        pipe.own.put(Face.EAST, at(4));
        blocks.load(at(3), BlockKind.PIPE, "test:gaspipe", null, Face.UP, pipe);
        blocks.setPipeFace(at(3), Face.WEST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        blocks.setPipeFace(at(3), Face.EAST, PipeFace.of(FaceMode.PUSH, Filter.NONE));
        load(4, BlockKind.CONVERTER, "test:engine", turnerData("test:engine", 0));

        assertThat(readout(1).celsius()).isEqualTo(1_600);

        run(200_000);

        assertThat(readout(4).state()).isEqualTo(Readout.State.TURNING);
        assertThat(readout(2).state()).isEqualTo(Readout.State.WORKING);
        ConverterSave engine = savedConverter(4);
        assertThat(engine.gas().amount()).isPositive();
        assertThat(savedConverter(2).gas().amount()).isGreaterThan(0);
    }

    @Test
    void aTurbineTurnsWithSteamFromASixteenHundredDegreeBoiler() {
        sixteenHundredParts();
        Host highHeat = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        highHeat.fuel = 100;
        load(1, BlockKind.LINE, "test:heatpipe", heated(316_000));
        load(2, BlockKind.CONVERTER, "test:boiler", boilerData(2_000, 0));
        PlacedBlocksTest.Host pipe = new PlacedBlocksTest.Host();
        pipe.own.put(Face.WEST, at(2));
        pipe.own.put(Face.EAST, at(4));
        blocks.load(at(3), BlockKind.PIPE, "test:gaspipe", null, Face.UP, pipe);
        blocks.setPipeFace(at(3), Face.WEST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        blocks.setPipeFace(at(3), Face.EAST, PipeFace.of(FaceMode.PUSH, Filter.NONE));
        load(4, BlockKind.CONVERTER, "test:turbine", turnerData("test:turbine", 0));

        assertThat(readout(1).celsius()).isEqualTo(1_600);

        run(200_000);

        assertThat(readout(4).state()).isEqualTo(Readout.State.TURNING);
        assertThat(readout(2).state()).isEqualTo(Readout.State.WORKING);
        ConverterSave turbine = savedConverter(4);
        assertThat(turbine.gas().amount()).isPositive();
        assertThat(savedConverter(2).gas().amount()).isGreaterThan(0);
    }

    @Test
    void aSixteenHundredSourceAndASixHundredSourceShareOneLine() {
        sixteenHundredParts();
        lists.sources().add("test", "test:firebox_600", 0, () -> SourceType.heating(3_000, 600));
        Host highHeat = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        highHeat.fuel = 100;
        Host firebox = load(2, BlockKind.SOURCE, "test:firebox_600", null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, "test:heatpipe", null);

        run(200_000);

        assertThat(readout(1).celsius()).isEqualTo(1_600);
        assertThat(highHeat.fuel).isLessThan(100);
        assertThat(firebox.fuel).isLessThan(100);
    }

    @Test
    void aHeatRecipeMachineBakesOnASixteenHundredDegreeLine() {
        sixteenHundredParts();
        lists.machines().add("test", "test:heat_machine", 0, () -> heatMachine().power(PowerKind.HEAT));
        lists.recipes().add("test", "test:bake", 0, () -> bake(1_000).needsHeat(100));
        Host highHeat = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        highHeat.fuel = 100;
        load(1, BlockKind.LINE, "test:heatpipe", heated(316_000));
        PlacedBlocksTest.Host kiln = new PlacedBlocksTest.Host();
        kiln.inputs.add("dirt");
        Map<String, Object> values = new HashMap<>(Map.of("Type", "test:heat_machine", "Private", false));
        values.putAll(Map.of("Tier", 1, "Upgrades", List.of(), "PaidForTier", List.of()));
        values.put("Energy", 0L);
        blocks.load(at(2), BlockKind.MACHINE, "test:heat_machine", new SavedData(6, values), Face.UP, kiln);

        assertThat(readout(1).celsius()).isEqualTo(1_600);

        run(10_000);

        assertThat(kiln.outputs).containsExactly("bar");
    }

    @Test
    void anElectricHeaterOnASixteenHundredDegreeLineAddsAndTakesNoHeat() {
        sixteenHundredParts();
        lists.converters().add("test", "test:heater", 0, () -> ConverterType.heating(2_000, 600));
        Host highHeat = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        highHeat.fuel = 100;
        load(1, BlockKind.LINE, "test:heatpipe", heated(316_000));
        load(2, BlockKind.CONVERTER, "test:heater", null);
        load(3, BlockKind.LINE, CABLE, null);
        load(4, BlockKind.STORE, BATTERY, chargedBattery(50_000));

        long before = energyAt(1);
        assertThat(before).isEqualTo(316_000);
        long charged = energyAt(4);

        run(100_000);

        assertThat(energyAt(1)).isEqualTo(316_000);
        assertThat(energyAt(2)).isEqualTo(1_000);
        assertThat(energyAt(1) + energyAt(2) + energyAt(3) + energyAt(4)).isEqualTo(before + charged);
    }

    private static MachineType heatMachine() {
        return MachineType.of("Kiln", List.of(MachineType.Tier.of(10_000, 500, Map.of())), 2);
    }

    private static RecipeType bake(long joules) {
        return RecipeType.of(
                "Kiln",
                joules,
                List.of(new RecipeType.Ingredient("dirt", 1)),
                List.of(new RecipeType.Result("bar", 1, 1_000)));
    }

    @Test
    void anElectricHeaterTurnsEveryJouleIntoHeatAtNoMoreThanItsPower() {
        heaterParts();
        load(0, BlockKind.STORE, BATTERY, chargedBattery(50_000));
        load(1, BlockKind.LINE, CABLE, null);
        load(2, BlockKind.CONVERTER, "test:heater", null);
        load(3, BlockKind.LINE, "test:heatpipe", null);

        run(1_000);

        assertThat(energyAt(3)).isBetween(900L, 1_000L);
        assertThat(energyAt(0) + energyAt(1) + energyAt(2) + energyAt(3)).isEqualTo(50_000);
    }

    @Test
    void anElectricHeaterWithNoPowerSaysSo() {
        heaterParts();
        load(2, BlockKind.CONVERTER, "test:heater", null);
        load(3, BlockKind.LINE, "test:heatpipe", null);
        run(200);
        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.NO_POWER);

        load(0, BlockKind.STORE, BATTERY, chargedBattery(50_000));
        load(1, BlockKind.LINE, CABLE, null);
        run(200);
        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.READY);
    }

    @Test
    void anElectricHeaterTakesNoMoreOnceItsPipeIsHotEnough() {
        heaterParts();
        load(0, BlockKind.STORE, BATTERY, chargedBattery(50_000));
        load(1, BlockKind.LINE, CABLE, null);
        load(2, BlockKind.CONVERTER, "test:heater", null);
        load(3, BlockKind.LINE, "test:heatpipe", null);
        run(30_000);
        long left = energyAt(0);

        run(10_000);

        assertThat(blocks.readout(at(3)).orElseThrow().celsius()).isEqualTo(100);
        assertThat(energyAt(0)).isEqualTo(left);
        assertThat(energyAt(1) + energyAt(2) + energyAt(3) + left).isEqualTo(50_000);
    }

    @Test
    void anElectricHeaterHasNoWayToTurnAround() {
        heaterParts();
        load(2, BlockKind.CONVERTER, "test:heater", null);

        assertThat(blocks.readout(at(2)).orElseThrow().mode()).isNull();
        assertThat(blocks.setMode(at(2), Readout.Mode.TO_SHAFT)).isFalse();
    }

    private long energyAt(int x) {
        return blocks.readout(at(x)).orElseThrow().energy();
    }

    private void heaterParts() {
        heatParts(0);
        lists.converters().add("test", "test:heater", 0, () -> ConverterType.heating(1_000, 100));
    }

    @Test
    void anAddonSourceBurnsWhatItsRuleNamesAndGetsExactlyThoseJoules() {
        rodBurner(view -> view.items().contains("rod") ? Optional.of(Fuel.item("rod", 3_000)) : Optional.empty());
        Host burner = load(0, BlockKind.SOURCE, "test:burner", null);
        load(1, BlockKind.LINE, CABLE, null);
        load(2, BlockKind.STORE, BATTERY, null);
        burner.inputs.addAll(List.of("rod", "rod", "ore"));
        burner.fuel = 5;

        run(20_000);

        assertThat(energyAt(0) + energyAt(1) + energyAt(2)).isEqualTo(6_000);
        assertThat(burner.inputs).containsExactly("ore");
        assertThat(burner.fuel).isEqualTo(5);
        assertThat(blocks.readout(at(0)).orElseThrow().state()).isEqualTo(Readout.State.NO_FUEL);
    }

    @Test
    void aFuelThatIsNotInTheSlotsMakesNothing() {
        rodBurner(view -> Optional.of(Fuel.item("uranium", 3_000)));
        Host burner = load(0, BlockKind.SOURCE, "test:burner", null);
        load(1, BlockKind.STORE, BATTERY, null);
        burner.inputs.add("rod");

        run(20_000);

        assertThat(energyAt(0) + energyAt(1)).isZero();
        assertThat(burner.inputs).containsExactly("rod");
    }

    @Test
    void aFuelThatBurnsForLessThanASecondStopsTheBlockAndIsKept() {
        rodBurner(view -> Optional.of(Fuel.item("rod", 999)));
        Host burner = load(0, BlockKind.SOURCE, "test:burner", null);
        burner.inputs.add("rod");

        run(1_000);

        assertThat(burner.inputs).containsExactly("rod");
        assertThat(blocks.readout(at(0)).orElseThrow().state()).isEqualTo(Readout.State.FAILED);
    }

    @Test
    void aBurnerWhoseNextFuelBreaksStopsAlone() {
        List<Supplier<Optional<Fuel>>> broken = List.of(
                () -> {
                    throw new IllegalStateException("broken addon");
                },
                () -> {
                    throw new NoSuchMethodError("broken addon");
                },
                () -> null,
                () -> Optional.of(Fuel.item("rod", 0)));
        for (Supplier<Optional<Fuel>> next : broken) {
            fuel = next;
            stopsAlone(1_000);
        }
    }

    @Test
    void aBurnerWhoseNextFuelIsSlowFiveTimesStopsAlone() {
        fuel = () -> {
            try {
                Thread.sleep(15);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return Optional.empty();
        };
        stopsAlone(30_000);
    }

    private Supplier<Optional<Fuel>> fuel;

    private void stopsAlone(int millis) {
        if (lists.sources().find("test:burner").isEmpty()) {
            rodBurner(view -> fuel.get());
        }
        blocks = fresh();
        Host burner = load(0, BlockKind.SOURCE, "test:burner", null);
        burner.inputs.add("rod");
        Host fine = load(5, BlockKind.SOURCE, GENERATOR, null);
        fine.fuel = 100;

        run(millis);

        assertThat(blocks.readout(at(0)).orElseThrow().state()).isEqualTo(Readout.State.FAILED);
        assertThat(blocks.readout(at(5)).orElseThrow().state()).isNotEqualTo(Readout.State.FAILED);
        assertThat(energyAt(5)).isPositive();
        assertThat(burner.inputs).containsExactly("rod");
    }

    @Test
    void aFuelThatIsNotThereIsAskedForOnlyEveryFiveSeconds() {
        int[] asked = {0};
        rodBurner(view -> {
            asked[0]++;
            return Optional.of(Fuel.item("uranium", 3_000));
        });
        load(0, BlockKind.SOURCE, "test:burner", null).inputs.add("rod");

        run(4_900);
        assertThat(asked[0]).isEqualTo(1);
        run(200);
        assertThat(asked[0]).isEqualTo(2);
    }

    @Test
    void aBurnSavedAndLoadedInTheMiddleMakesExactlyTheFuelsJoules() {
        rodBurner(view -> view.items().contains("rod") ? Optional.of(Fuel.item("rod", 3_000)) : Optional.empty());
        load(0, BlockKind.SOURCE, "test:burner", null).inputs.add("rod");
        run(2_350);
        assertThat(energyAt(0)).isBetween(1L, 2_999L);

        SavedData away = blocks.unload(at(0));
        blocks = fresh();
        load(0, BlockKind.SOURCE, "test:burner", away);
        run(20_000);

        assertThat(energyAt(0)).isEqualTo(3_000);
    }

    @Test
    void anEmptyBurnerAsksWhatToBurnOnlyEveryFiveSeconds() {
        int[] asked = {0};
        rodBurner(view -> {
            asked[0]++;
            return Optional.empty();
        });
        load(0, BlockKind.SOURCE, "test:burner", null);

        run(20_000);

        assertThat(asked[0]).isBetween(4, 5);
    }

    @Test
    void aVerySmallShareStillBurns() {
        lists.sources()
                .add(
                        "test",
                        "test:slow",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 1_000)
                                .capacity(100_000)
                                .burner(new SourceRule() {
                                    @Override
                                    public Share share(BlockView view) {
                                        return Share.of(7);
                                    }

                                    @Override
                                    public Optional<Fuel> nextFuel(BlockView view) {
                                        return Optional.of(Fuel.item("rod", 3_000));
                                    }
                                }));
        Host burner = load(0, BlockKind.SOURCE, "test:slow", null);
        burner.inputs.add("rod");

        run(20_000);

        assertThat(energyAt(0)).isBetween(130L, 140L);
    }

    @Test
    void aHeaterThatIsGoneOrClosedOffWarmsNothing() {
        heaterParts();
        load(0, BlockKind.STORE, BATTERY, chargedBattery(50_000));
        load(1, BlockKind.LINE, CABLE, null);
        load(2, BlockKind.CONVERTER, "test:heater", null);
        load(3, BlockKind.LINE, "test:heatpipe", null);
        run(1_000);
        long warm = energyAt(3);

        blocks.setFace(at(2), Face.EAST, false);
        run(1_000);
        assertThat(energyAt(3)).isEqualTo(warm);

        blocks.setFace(at(2), Face.EAST, true);
        run(1_000);
        long warmer = energyAt(3);
        assertThat(warmer).isGreaterThan(warm);

        blocks.remove(at(2));
        run(1_000);
        assertThat(energyAt(3)).isEqualTo(warmer);
    }

    @Test
    void theNextShortFuelIsTakenAsSoonAsTheLastOneIsBurnt() {
        rodBurner(view -> Optional.of(Fuel.item("rod", 1_000)));
        Host burner = load(0, BlockKind.SOURCE, "test:burner", null);
        burner.inputs.addAll(List.of("rod", "rod", "rod"));

        run(6_500);

        assertThat(burner.inputs).isEmpty();
        assertThat(energyAt(0)).isEqualTo(3_000);
    }

    @Test
    void aBrokenHeatSourceWarmsItsPipeNoFurther() {
        heaterParts();
        Host firebox = load(0, BlockKind.SOURCE, "test:firebox", null);
        firebox.fuel = 100;
        run(30_000);
        load(1, BlockKind.LINE, "test:heatpipe", null);
        run(100);

        blocks.remove(at(0));
        long warm = energyAt(1);
        run(2_000);

        assertThat(energyAt(1)).isLessThanOrEqualTo(warm);
    }

    @Test
    void aHeatSourceShowsItsLinesTemperatureAndTheHighestItReaches() {
        heaterParts();
        Host firebox = load(0, BlockKind.SOURCE, "test:firebox", null);
        firebox.fuel = 100;
        run(100);
        assertThat(readout(0).celsius()).isNull();
        assertThat(readout(0).topCelsius()).isEqualTo(100);

        load(1, BlockKind.LINE, "test:heatpipe", null);
        run(1_000);

        assertThat(readout(0).celsius()).isEqualTo(readout(1).celsius()).isGreaterThan(20);
        assertThat(readout(0).capacity()).isPositive();
        assertThat(readout(1).topCelsius()).isNull();

        blocks.setFace(at(0), Face.EAST, false);
        assertThat(readout(0).celsius()).isNull();
        blocks.setFace(at(0), Face.EAST, true);
        blocks.setFace(at(1), Face.WEST, false);
        assertThat(readout(0).celsius()).isNull();
    }

    @Test
    void aHeatSourceBetweenTwoLinesShowsTheHotterOne() {
        heaterParts();
        load(0, BlockKind.LINE, "test:heatpipe", heated(2_000));
        load(1, BlockKind.SOURCE, "test:firebox", null);
        load(2, BlockKind.LINE, "test:heatpipe", heated(8_000));
        run(50);

        assertThat(readout(1).celsius())
                .isEqualTo(readout(2).celsius())
                .isGreaterThan(readout(0).celsius());
    }

    @Test
    void aHeaterShowsTheTemperatureOfItsHeatLine() {
        heaterParts();
        load(0, BlockKind.STORE, BATTERY, chargedBattery(50_000));
        load(1, BlockKind.LINE, CABLE, null);
        load(2, BlockKind.CONVERTER, "test:heater", null);
        load(3, BlockKind.LINE, "test:heatpipe", null);
        run(5_000);

        assertThat(readout(2).celsius()).isEqualTo(readout(3).celsius()).isGreaterThan(20);
        assertThat(readout(2).topCelsius()).isPositive();
    }

    private Readout readout(int x) {
        return blocks.readout(at(x)).orElseThrow();
    }

    @Test
    void aBrokenHeaterWarmsItsPipeNoFurther() {
        heaterParts();
        load(0, BlockKind.STORE, BATTERY, chargedBattery(50_000));
        load(1, BlockKind.LINE, CABLE, null);
        load(2, BlockKind.CONVERTER, "test:heater", null);
        run(5_000);
        load(3, BlockKind.LINE, "test:heatpipe", null);
        run(50);

        blocks.remove(at(2));
        long warm = energyAt(3);
        run(2_000);

        assertThat(energyAt(3)).isLessThanOrEqualTo(warm);
    }

    private void rodBurner(Function<BlockView, Optional<Fuel>> next) {
        lists.sources()
                .add(
                        "test",
                        "test:burner",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 1_000)
                                .capacity(100_000)
                                .burner(new SourceRule() {
                                    @Override
                                    public Share share(BlockView view) {
                                        return Share.of(500);
                                    }

                                    @Override
                                    public Optional<Fuel> nextFuel(BlockView view) {
                                        return next.apply(view);
                                    }
                                }));
    }

    private static SavedData heated(long joules) {
        return CableData.FORMAT.write(new CableData(joules, Set.of(), 200));
    }

    private void heatParts(long milliwattsLost) {
        lists.lines()
                .add(
                        "test",
                        "test:heatpipe",
                        0,
                        () -> LineType.of(PowerKind.HEAT, 200, 10_000).loses(milliwattsLost));
        lists.sources().add("test", "test:firebox", 0, () -> SourceType.heating(3_000, 100));
        lists.sources().add("test", HIGH_HEAT, 0, () -> SourceType.heating(3_000, 1_600));
        lists.sources()
                .add("test", "test:lava", 0, () -> SourceType.heating(500, 700).rule(view -> Share.FULL));
    }

    /** A pipe changes the slots without telling the block. */
    @Test
    void anIdleMachineStartsWhenItemsAppearInItsSlots() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        run(60_000);

        furnace.inputs.add("ore");
        run(2_000);

        assertThat(furnace.outputs).containsExactly("bar");
    }

    @Test
    void aGeneratorThatRanOutStartsWhenFuelAppearsInItsSlot() {
        Host generator = load(0, BlockKind.SOURCE, GENERATOR, null);
        run(60_000);
        assertThat(blocks.readout(at(0)).orElseThrow().energy()).isZero();

        generator.fuel = 1;
        run(500);

        assertThat(blocks.readout(at(0)).orElseThrow().energy()).isEqualTo(500);
    }

    @Test
    void aMachineWithAFullOutputGoesOnWhenItsResultsAreTaken() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        furnace.inputs.add("ore");
        run(500);
        furnace.full = true;
        run(60_000);
        assertThat(blocks.readout(at(0)).orElseThrow().state()).isEqualTo(Readout.State.OUTPUT_FULL);
        assertThat(furnace.outputs).isEmpty();

        furnace.full = false;
        furnace.inputs.add("ore");
        run(2_000);

        assertThat(furnace.outputs).containsExactly("bar", "bar");
    }

    @Test
    void aSpeedUpgradeMakesTheFurnaceFaster() {
        assertThat(millisToSmelt(List.of())).isEqualTo(1_000);
        assertThat(millisToSmelt(List.of("speed"))).isEqualTo(500);
    }

    @Test
    void movedItemsAreSavedAtOnceButEnergyEveryFiveSeconds() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        furnace.inputs.add("ore");

        run(50);
        assertThat(furnace.saves).isEqualTo(1);
        run(500);
        assertThat(furnace.saves).isEqualTo(1);
        run(450);
        assertThat(furnace.outputs).containsExactly("bar");
        assertThat(furnace.saves).isEqualTo(2);
    }

    @Test
    void aBlockThatDidNotChangeIsNotSavedAgain() {
        Host battery = load(0, BlockKind.STORE, BATTERY, null);

        run(5_000);
        assertThat(battery.saves).isEqualTo(1);
        run(20_000);
        assertThat(battery.saves).isEqualTo(1);
    }

    @Test
    void unloadingAndLoadingAgainKeepsAJobAndTheEnergy() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        load(1, BlockKind.LINE, CABLE, cable(300));
        furnace.inputs.add("ore");
        run(500);

        SavedData machine = blocks.unload(at(0));
        SavedData cable = blocks.unload(at(1));
        blocks = fresh();
        Host again = load(0, BlockKind.MACHINE, FURNACE, machine);
        load(1, BlockKind.LINE, CABLE, cable);
        run(500);

        assertThat(again.outputs).containsExactly("bar");
    }

    @Test
    void breakingDropsWhatIsInsideOnlyOnce() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of("speed")));
        furnace.inputs.add("ore");
        run(50);

        var removed = blocks.remove(at(0)).orElseThrow();

        assertThat(removed.drops()).containsExactlyInAnyOrder("speed", "ore");
        assertThat(removed.item()).isEmpty();
        assertThat(removed.energyLost()).isEqualTo(950);
        assertThat(blocks.remove(at(0))).isEmpty();
    }

    @Test
    void aBatteryItemKeepsItsChargeButNotItsOwner() {
        SavedData item = chargedBattery(5_000);
        load(0, BlockKind.STORE, BATTERY, item);
        blocks.own(at(0), PLAYER);

        assertThat(blocks.access(at(0)).owner()).isEqualTo(PLAYER);
        assertThat(blocks.remove(at(0)).orElseThrow().item()).contains(item);
    }

    @Test
    void aCableThatChangesShapeKeepsItsEnergyAndDropsNothing() {
        load(0, BlockKind.LINE, CABLE, cable(300));
        load(1, BlockKind.LINE, CABLE, cable(100));
        run(50);

        SavedData next = blocks.replace(at(0), BlockKind.LINE, CABLE, null);
        assertThat(blocks.remove(at(0))).isEmpty();
        load(0, BlockKind.LINE, CABLE, next);
        run(50);

        assertThat(blocks.grid().lines().total()).isEqualTo(400);
        assertThat(blocks.grid().lines().all()).hasSize(1);
    }

    @Test
    void placingAChargedBatteryKeepsItsChargeAndThePlacerAndDropsNothing() {
        load(0, BlockKind.STORE, BATTERY, null);
        blocks.own(at(0), PLAYER);

        SavedData next = blocks.replace(at(0), BlockKind.STORE, BATTERY, chargedBattery(5_000));
        assertThat(blocks.remove(at(0))).isEmpty();
        load(0, BlockKind.STORE, BATTERY, next);

        assertThat(blocks.access(at(0)).owner()).isEqualTo(PLAYER);
        assertThat(blocks.remove(at(0)).orElseThrow().item()).contains(chargedBattery(5_000));
    }

    @Test
    void aChargedBatteryThatIsReplacedByAnotherOneStillDropsItsCharge() {
        load(0, BlockKind.STORE, BATTERY, chargedBattery(3_000));

        assertThat(blocks.replace(at(0), BlockKind.STORE, BATTERY, chargedBattery(5_000)))
                .isEqualTo(chargedBattery(5_000));
        assertThat(blocks.remove(at(0)).orElseThrow().item()).contains(chargedBattery(3_000));
    }

    @Test
    void placingAGeneratorWithFuelLeftKeepsTheBurnTimeAndThePlacer() {
        SavedData item = new SavedData(
                5, Map.of("Type", GENERATOR, "Private", false, "BurnMillis", 700L, "Energy", 0L, "Millijoules", 0L));
        load(0, BlockKind.SOURCE, GENERATOR, null);
        blocks.own(at(0), PLAYER);

        SavedData next = blocks.replace(at(0), BlockKind.SOURCE, GENERATOR, item);
        assertThat(blocks.remove(at(0))).isEmpty();
        load(0, BlockKind.SOURCE, GENERATOR, next);

        assertThat(blocks.access(at(0)).owner()).isEqualTo(PLAYER);
        assertThat(blocks.remove(at(0)).orElseThrow().item()).contains(item);
    }

    @Test
    void anotherKindOfBlockDoesNotTakeTheContents() {
        load(0, BlockKind.STORE, BATTERY, chargedBattery(5_000));

        assertThat(blocks.replace(at(0), BlockKind.LINE, CABLE, null)).isNull();
        assertThat(blocks.remove(at(0)).orElseThrow().item()).contains(chargedBattery(5_000));
    }

    /** Hytale takes the old block out before it adds the new one. */
    @Test
    void aBatteryPlacedOverACableTakesItsPlaceAndTheCableLeavesItsEnergyToTheLine() {
        load(0, BlockKind.LINE, CABLE, cable(300));
        load(1, BlockKind.LINE, CABLE, cable(100));

        SavedData next = blocks.replace(at(0), BlockKind.STORE, BATTERY, null);
        var removed = blocks.remove(at(0)).orElseThrow();
        load(0, BlockKind.STORE, BATTERY, next);

        assertThat(removed.energyLost()).isZero();
        assertThat(blocks.grid().lines().total()).isEqualTo(400);
        assertThat(blocks.remove(at(0)).orElseThrow().item()).isEmpty();
        assertThat(blocks.grid().lines().total()).isEqualTo(400);
    }

    @Test
    void aMachineWithAClosedFaceGetsNoPowerUntilItIsOpenedAgain() {
        load(0, BlockKind.LINE, CABLE, cable(300));
        load(1, BlockKind.MACHINE, FURNACE, null);

        assertThat(blocks.setFace(at(1), Face.WEST, false)).isTrue();
        run(50);
        assertThat(blocks.grid().lines().total()).isEqualTo(300);

        assertThat(blocks.setFace(at(1), Face.WEST, true)).isTrue();
        run(50);
        assertThat(blocks.grid().lines().total()).isZero();
    }

    @Test
    void aClosedFaceOfAMachineIsSavedAtOnceAndLoadedAgain() {
        Host furnace = load(1, BlockKind.MACHINE, FURNACE, null);

        blocks.setFace(at(1), Face.WEST, false);
        assertThat(furnace.saves).isEqualTo(1);
        SavedData saved = blocks.unload(at(1));
        load(1, BlockKind.MACHINE, FURNACE, saved);
        load(0, BlockKind.LINE, CABLE, cable(300));
        run(50);

        assertThat(blocks.closed(at(1))).containsExactly(Face.WEST);
        assertThat(blocks.grid().lines().total()).isEqualTo(300);
    }

    @Test
    void closingAFaceOfACableCutsTheLineAndLosesNoEnergy() {
        load(0, BlockKind.LINE, CABLE, cable(300));
        load(1, BlockKind.LINE, CABLE, cable(100));
        run(50);
        assertThat(blocks.grid().lines().all()).hasSize(1);

        blocks.setFace(at(0), Face.EAST, false);
        run(50);

        assertThat(blocks.grid().lines().all()).hasSize(2);
        assertThat(blocks.grid().lines().total()).isEqualTo(400);
        assertThat(blocks.closed(at(0))).containsExactly(Face.EAST);
    }

    @Test
    void aFaceOfABlockThatIsOffOrGoneCannotBeChanged() {
        SavedData newer = new SavedData(99, Map.of("Secret", 1));
        Host off = load(0, BlockKind.STORE, BATTERY, newer);

        assertThat(blocks.setFace(at(0), Face.UP, false)).isFalse();
        assertThat(blocks.setFace(at(9), Face.UP, false)).isFalse();
        assertThat(off.saves).isZero();
        assertThat(blocks.unload(at(0))).isEqualTo(newer);
    }

    @Test
    void aStoredCableCarriesItsShareAndItsClosedFaces() {
        SavedData old = CableData.FORMAT.write(new CableData(300, Set.of(Face.UP)));

        SavedData carried = PlacedBlocks.carry(BlockKind.LINE, old, cable(50));

        assertThat(CableData.FORMAT.read(carried).value().value()).isEqualTo(new CableData(350, Set.of(Face.UP)));
    }

    @Test
    void aBlockFromANewerVersionStaysOffAndIsKeptUntouched() {
        SavedData newer = new SavedData(99, Map.of("Secret", 1));
        Map<String, BlockKind> kinds = Map.of(
                CABLE,
                BlockKind.LINE,
                BATTERY,
                BlockKind.STORE,
                GENERATOR,
                BlockKind.SOURCE,
                "test:engine",
                BlockKind.SOURCE,
                FURNACE,
                BlockKind.MACHINE,
                "test:converter",
                BlockKind.CONVERTER);
        kinds.forEach((type, kind) -> {
            Host host = load(0, kind, type, newer);
            run(5_000);

            assertThat(host.saves).as(type).isZero();
            assertThat(blocks.remove(at(0)).orElseThrow().item()).contains(newer);
        });
        assertThat(log.contains("stays off and keeps its data")).isTrue();
    }

    @Test
    void aBlockWhoseAddonIsGoneKeepsItsData() {
        SavedData charged = block("gone:battery", Map.of("Energy", 5_000L));
        load(0, BlockKind.STORE, "gone:battery", charged);
        load(
                5,
                BlockKind.MACHINE,
                "gone:machine",
                block("gone:machine", furnaceWith(700, List.of("speed")).values()));

        run(5_000);

        assertThat(blocks.unload(at(0))).isEqualTo(charged);
        assertThat(blocks.remove(at(5)).orElseThrow().drops()).containsExactly("speed");
        assertThat(log.contains("gone:battery at " + at(0) + " stays off: no installed mod adds it"))
                .isTrue();
    }

    @Test
    void aBlockWhoseEntryIsTakenOutWhileItRunsIsOffAndGoesOnWhenItIsBack() {
        Map<String, Object> burning = Map.of("BurnMillis", 700L, "Energy", 1_000L, "Millijoules", 0L);
        List<Late> saved = List.of(
                new Late(BlockKind.LINE, "late:cable", cable(300)),
                new Late(
                        BlockKind.STORE,
                        "late:battery",
                        new SavedData(
                                3,
                                block("late:battery", Map.of("Energy", 5_000L)).values())),
                new Late(
                        BlockKind.SOURCE,
                        "late:generator",
                        new SavedData(5, block("late:generator", burning).values())),
                new Late(
                        BlockKind.SOURCE,
                        "late:engine",
                        new SavedData(5, block("late:engine", burning).values())),
                new Late(
                        BlockKind.CONVERTER,
                        "late:converter",
                        ConverterSave.FORMAT.write(new MachineBlock<>(
                                "late:converter", Access.NOBODY, new ConverterSave(true, new ConverterData(400, 3))))),
                new Late(
                        BlockKind.TANK,
                        "late:tank",
                        TankData.FORMAT.write(new MachineBlock<>(
                                "late:tank", Access.NOBODY, new TankData("sciencecore:water", 1_500)))),
                new Late(
                        BlockKind.PIPE,
                        "late:pipe",
                        PipeSave.FORMAT.write(
                                new MachineBlock<>("late:pipe", new Access(PLAYER, true), PipeSave.NEW))));
        List<Subscription> entries = addLate();
        for (int i = 0; i < saved.size(); i++) {
            load(10 * i, saved.get(i).kind(), saved.get(i).type(), saved.get(i).saved());
        }
        run(50);

        entries.forEach(Subscription::close);
        run(6_000);

        for (int i = 0; i < saved.size(); i++) {
            assertThat(blocks.readout(at(10 * i)).orElseThrow().state())
                    .as(saved.get(i).type())
                    .isEqualTo(Readout.State.TYPE_MISSING);
        }

        addLate();
        run(50);

        for (int i = 0; i < saved.size(); i++) {
            assertThat(blocks.readout(at(10 * i)).orElseThrow().state())
                    .as(saved.get(i).type())
                    .isNotEqualTo(Readout.State.TYPE_MISSING);
            assertThat(blocks.unload(at(10 * i)))
                    .as(saved.get(i).type())
                    .isEqualTo(saved.get(i).saved());
        }
    }

    /** There are no lines for it yet, so it must not end up on a cable. */
    @Test
    void aBlockOfAnUnknownKindOfPowerStaysOffAndKeepsItsData() {
        lists.lines().add("mana", "mana:line", 0, () -> LineType.of("mana:mana", 1_000, 10_000));
        lists.stores().add("mana", "mana:store", 0, () -> StoreType.of("mana:mana", 1_000_000, 2_000));
        lists.sources().add("mana", "mana:source", 0, () -> SourceType.of("mana:mana", 1_000));
        SavedData store = block("mana:store", Map.of("Energy", 5_000L));
        SavedData source = block("mana:source", Map.of("BurnMillis", 700L, "Energy", 1_000L, "Millijoules", 0L));
        load(0, BlockKind.LINE, "mana:line", cable(300));
        load(1, BlockKind.STORE, "mana:store", store);
        load(2, BlockKind.LINE, CABLE, null);
        load(3, BlockKind.SOURCE, "mana:source", source);

        run(5_000);

        for (int x : new int[] {0, 1, 3}) {
            assertThat(blocks.readout(at(x)).orElseThrow().state())
                    .as("block %s", x)
                    .isEqualTo(Readout.State.TYPE_MISSING);
        }
        assertThat(blocks.readout(at(2)).orElseThrow().energy()).isZero();
        assertThat(blocks.unload(at(0))).isEqualTo(cable(300));
        assertThat(blocks.unload(at(1))).isEqualTo(store);
        assertThat(blocks.unload(at(3))).isEqualTo(source);
    }

    @Test
    void aMachineWhoseEntryIsReplacedInAJobKeepsTheJobAndWorksWithTheNewNumbers() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        furnace.inputs.add("ore");
        run(500);
        Object opened = blocks.identity(at(0));

        lists.machines().add("test", FURNACE, 0, () -> furnace(1_000));
        run(50);

        assertThat(blocks.readout(at(0)).orElseThrow().watts()).isEqualTo(1_000);
        assertThat(blocks.identity(at(0))).as("an open screen stays valid").isSameAs(opened);
        assertThat(furnace.inputs).isEmpty();
        run(200);
        assertThat(furnace.outputs).containsExactly("bar");
        assertThat(blocks.readout(at(0)).orElseThrow().energy()).isEqualTo(500);
    }

    @Test
    void aLineKeepsItsEnergyWhenTheEntryOfItsCablesIsReplaced() {
        for (int x = 0; x < 5; x++) {
            load(x, BlockKind.LINE, CABLE, cable(101 + x));
        }
        run(50);

        lists.lines().add("test", CABLE, 0, () -> LineType.of(PowerKind.ELECTRICITY, 2_000, 10_000));
        run(50);

        Readout line = blocks.readout(at(2)).orElseThrow();
        assertThat(line.energy()).isEqualTo(515);
        assertThat(line.capacity()).isEqualTo(10_000);
    }

    @Test
    void aStoppedMachineTriesAgainOnlyWhenItsOwnEntryIsAddedAgain() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        furnace.failing = true;
        furnace.inputs.add("ore");
        run(50);
        furnace.failing = false;

        lists.machines().add("test", "test:other", 0, () -> furnace(500));
        run(1_000);
        assertThat(blocks.readout(at(0)).orElseThrow().state()).isEqualTo(Readout.State.FAILED);

        lists.machines().add("test", FURNACE, 0, () -> furnace(500));
        run(1_050);
        assertThat(furnace.outputs).containsExactly("bar");
    }

    @Test
    void aStoppedMachineTriesAgainAfterARestart() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        furnace.failing = true;
        run(50);

        SavedData saved = blocks.unload(at(0));
        blocks = fresh();
        load(0, BlockKind.MACHINE, FURNACE, saved).inputs.add("ore");
        run(50);

        assertThat(blocks.readout(at(0)).orElseThrow().state()).isEqualTo(Readout.State.WORKING);
    }

    @Test
    void aBlockIsSavedAsItIsNowWhenItsEntryIsTakenOut() {
        var entry = lists.sources()
                .add(
                        "late",
                        "late:generator",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 1_000).capacity(1_000));
        Host generator = load(0, BlockKind.SOURCE, "late:generator", null);
        generator.fuel = 1;
        run(500);

        entry.close();
        run(50);

        assertThat(generator.saved.values()).containsEntry("Energy", 500L);
    }

    @Test
    void aBlockThatCannotBeWrittenIsNotThrownAwayWhenItsEntryChanges() {
        load(0, BlockKind.MACHINE, FURNACE, furnaceWith(700, List.of("speed")));
        items.unwritable = true;

        lists.machines().add("test", FURNACE, 0, () -> furnace(1_000));
        run(50);
        items.unwritable = false;

        assertThat(blocks.remove(at(0)).orElseThrow().drops()).containsExactly("speed");
    }

    @Test
    void aMachineThatFailsStopsAloneAndIsNamed() {
        Host broken = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        broken.failing = true;
        Host fine = load(5, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        fine.inputs.add("ore");

        run(1_000);

        assertThat(fine.outputs).containsExactly("bar");
        assertThat(log.lines.stream().filter(line -> line.contains("Stopped " + FURNACE)))
                .hasSize(1);
    }

    @Test
    void healthyBlocksAreNoProblem() {
        load(0, BlockKind.LINE, CABLE, cable(300));
        load(1, BlockKind.MACHINE, FURNACE, null);
        load(2, BlockKind.SOURCE, GENERATOR, null);
        run(100);

        assertThat(blocks.problems()).isEmpty();
    }

    @Test
    void aStoppedMachineAndAMissingAddonAreListedWithTheirReason() {
        load(0, BlockKind.MACHINE, FURNACE, null).failing = true;
        load(5, BlockKind.STORE, "gone:battery", null);
        run(50);

        assertThat(blocks.problems())
                .containsExactly(
                        new Problem(at(0), FURNACE, Readout.State.FAILED, "broken addon"),
                        new Problem(at(5), "gone:battery", Readout.State.TYPE_MISSING, ""));
    }

    @Test
    void aStoppedMachineWorksAgainAfterResume() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        furnace.failing = true;
        furnace.inputs.add("ore");
        run(50);

        furnace.failing = false;
        run(1_000);
        assertThat(furnace.outputs).isEmpty();

        assertThat(blocks.resume(at(0))).isTrue();
        run(1_000);
        assertThat(furnace.outputs).containsExactly("bar");
        assertThat(blocks.problems()).isEmpty();
        assertThat(blocks.resume(at(0))).isFalse();
    }

    @Test
    void aPausedLineIsListedOnceAndRunsAgainAfterResume() {
        load(1, BlockKind.LINE, CABLE, cable(300));
        load(2, BlockKind.LINE, CABLE, cable(300));
        boolean[] failing = {true};
        blocks.grid()
                .attach(
                        at(3),
                        new Device() {
                            @Override
                            public long demand() {
                                if (failing[0]) {
                                    throw new IllegalStateException("bad device");
                                }
                                return 0;
                            }
                        },
                        Set.of(Face.values()));
        run(50);

        assertThat(blocks.problems()).containsExactly(new Problem(at(1), CABLE, Readout.State.FAILED, "bad device"));
        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.FAILED);

        failing[0] = false;
        run(50);
        assertThat(blocks.problems()).hasSize(1);
        assertThat(blocks.resume(at(2))).isTrue();
        run(50);
        assertThat(blocks.problems()).isEmpty();
        assertThat(blocks.resume(at(2))).isFalse();
    }

    @Test
    void aLineAtItsLimitNamesItsWeakestCable() {
        lists.lines().add("test", "test:thin", 0, () -> LineType.of(PowerKind.ELECTRICITY, 1_000, 100));
        load(1, BlockKind.LINE, CABLE, cable(300));
        load(2, BlockKind.LINE, "test:thin", cable(300));
        load(3, BlockKind.MACHINE, FURNACE, null);
        run(50);

        assertThat(blocks.problems()).containsExactly(new Problem(at(2), "test:thin", Readout.State.AT_LIMIT, ""));

        blocks.remove(at(3));
        run(50);
        assertThat(blocks.problems()).isEmpty();
    }

    @Test
    void aJobIsAnnouncedOnceWhenItStartsAndOnceWhenItEnds() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        furnace.inputs.add("ore");

        run(50);
        assertThat(events).containsExactly(new JobStarted(address(0), FURNACE));
        run(5_000);
        assertThat(events).containsExactly(new JobStarted(address(0), FURNACE), new JobFinished(address(0), FURNACE));
    }

    @Test
    void theJobsDeliveredBeforeALaterDeliveryThrowsAreStillAnnounced() {
        Map<String, Object> done =
                Map.of("Ingredients", List.of("ore"), "Results", List.of("bar"), "Joules", 500L, "Paid", 500L);
        Map<String, Object> values = new HashMap<>(furnaceWith(0, List.of()).values());
        values.put("Jobs", List.of(done, done));
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, new SavedData(1, values));
        furnace.addsBeforeFailing = 1;

        blocks.step(50);

        assertThat(events)
                .filteredOn(JobFinished.class::isInstance)
                .containsExactly(new JobFinished(address(0), FURNACE));
        assertThat((List<?>) furnace.saved.values().get("Jobs")).hasSize(1);
    }

    @Test
    void aJobThatFitsInOneStepIsAnnouncedInOrder() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        furnace.inputs.add("ore");

        blocks.step(1_000);

        assertThat(events).containsExactly(new JobStarted(address(0), FURNACE), new JobFinished(address(0), FURNACE));
    }

    @Test
    void aStoppedMachineIsAnnouncedOnceWithItsReason() {
        load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of())).failing = true;
        run(500);
        assertThat(events).containsExactly(new MachineStopped(address(0), FURNACE, "broken addon"));
    }

    @Test
    void aPausedLineIsAnnouncedAndLoggedOnce() {
        load(1, BlockKind.LINE, CABLE, cable(300));
        load(2, BlockKind.LINE, CABLE, cable(300));
        blocks.grid()
                .attach(
                        at(3),
                        new Device() {
                            @Override
                            public long demand() {
                                throw new IllegalStateException("bad device");
                            }
                        },
                        Set.of(Face.values()));
        run(500);

        assertThat(events).containsExactly(new LinePaused(address(1), CABLE, "bad device"));
        assertThat(log.lines).filteredOn(line -> line.contains("bad device")).hasSize(1);
    }

    @Test
    void aListenerMayBreakTheMachineItHearsAbout() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        furnace.inputs.add("ore");
        List<String> drops = new ArrayList<>();
        bus.subscribe(
                JobStarted.class,
                event -> drops.addAll(
                        blocks.remove(event.at().pos()).orElseThrow().drops()));

        run(5_000);

        assertThat(drops).containsExactly("ore");
        assertThat(furnace.outputs).isEmpty();
    }

    @Test
    void randomUnloadingAndReplacingNeverCreatesOrLosesEnergy() {
        for (long seed = 1; seed <= 200; seed++) {
            Random random = new Random(seed);
            blocks = fresh();
            Map<Integer, SavedData> away = new HashMap<>();
            for (int x = 0; x < 6; x++) {
                load(x, BlockKind.LINE, CABLE, cable(random.nextInt(1_000)));
            }
            load(6, BlockKind.STORE, BATTERY, chargedBattery(10_000));
            long expected = energy(away);
            for (int i = 1; i <= 200; i++) {
                int x = random.nextInt(7);
                BlockKind kind = x == 6 ? BlockKind.STORE : BlockKind.LINE;
                String type = x == 6 ? BATTERY : CABLE;
                if (away.containsKey(x)) {
                    load(x, kind, type, away.remove(x));
                } else if (random.nextBoolean()) {
                    away.put(x, blocks.unload(at(x)));
                } else {
                    load(x, kind, type, blocks.replace(at(x), kind, type, null));
                }
                blocks.step(1 + random.nextInt(100));
                assertThat(energy(away)).as("seed %s, step %s", seed, i).isEqualTo(expected);
            }
        }
    }

    /** Everything in the cables, plus the battery, wherever they are. */
    private long energy(Map<Integer, SavedData> away) {
        long sum = blocks.grid().lines().total();
        for (Map.Entry<Integer, SavedData> entry : away.entrySet()) {
            sum += (Long) entry.getValue().values().get("Energy");
        }
        if (!away.containsKey(6)) {
            SavedData battery = blocks.unload(at(6));
            sum += (Long) battery.values().get("Energy");
            load(6, BlockKind.STORE, BATTERY, battery);
        }
        return sum;
    }

    @Test
    void anUpgradeForJobsMakesAMachineWorkOnTwoAtOnce() {
        lists.upgrades()
                .add("test", "test:jobs", 0, () -> UpgradeType.of("jobs").change(UpgradeType.JOBS, 1));
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of("jobs")));
        furnace.inputs.addAll(List.of("ore", "ore"));

        run(100);

        assertThat(furnace.inputs).isEmpty();
        assertThat(readout(0).jobJoules()).isEqualTo(1_000);
    }

    @Test
    void theReadoutListsEachJobWithWhatItMakesAndHowFarItIs() {
        lists.upgrades()
                .add("test", "test:jobs", 0, () -> UpgradeType.of("jobs").change(UpgradeType.JOBS, 1));
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of("jobs")));
        furnace.inputs.add("ore");
        run(100);
        furnace.inputs.add("ore");
        run(100);

        assertThat(readout(0).jobs())
                .containsExactlyInAnyOrder(
                        new Readout.JobLine(Map.of("bar", 1), List.of(), 100, 500),
                        new Readout.JobLine(Map.of("bar", 1), List.of(), 50, 500));
    }

    @Test
    void theJobListSaysWhatAJobPoursOut() {
        Host host = washer(300, 100, List.of(tank(true, "test:water", 40)));
        host.inputs.add("dirt");
        host.benchRank = new Recipe.Rank(1, 1, "test");
        run(100);

        assertThat(readout(0).jobs())
                .singleElement()
                .extracting(Readout.JobLine::pours)
                .isEqualTo(List.of(new ContentAmount(LIQUIDS, "test:mud", 30)));
    }

    /** A furnace with a full buffer and nothing to do, run until it has gone to sleep. */
    private Host asleep() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(500, List.of()));
        run(1_000);
        int asked = furnace.recipeAsks;
        run(1_000);
        assertThat(furnace.recipeAsks).isEqualTo(asked);
        return furnace;
    }

    @Test
    void aMachineOnACableWithNothingToDoSleepsToo() {
        load(1, BlockKind.LINE, CABLE, null);
        load(2, BlockKind.STORE, BATTERY, chargedBattery(5_000));
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, null);
        run(2_000);
        int asked = furnace.recipeAsks;

        run(1_000);

        assertThat(readout(0).energy()).isEqualTo(1_000);
        assertThat(furnace.recipeAsks).isEqualTo(asked);
    }

    @Test
    void anItemWakesASleepingMachine() {
        Host furnace = asleep();
        furnace.inputs.add("ore");

        run(1_000);

        assertThat(furnace.outputs).containsExactly("bar");
    }

    @Test
    void energyThatArrivesWakesASleepingMachine() {
        Host furnace = asleep();
        int before = furnace.recipeAsks;
        load(1, BlockKind.LINE, CABLE, null);
        load(2, BlockKind.STORE, BATTERY, chargedBattery(5_000));

        run(1_000);

        assertThat(readout(0).energy()).isGreaterThan(500);
        assertThat(furnace.recipeAsks).isGreaterThan(before);
    }

    @Test
    void aSideOrAFaceSetWakesASleepingMachine() {
        Host furnace = asleep();
        int before = furnace.recipeAsks;
        blocks.setSide(at(0), Face.EAST, ContentKind.ITEMS, SideMode.OFF);
        run(1_000);
        assertThat(furnace.recipeAsks).isGreaterThan(before);

        int again = furnace.recipeAsks;
        blocks.setFace(at(0), Face.UP, false);
        run(1_000);
        assertThat(furnace.recipeAsks).isGreaterThan(again);
    }

    @Test
    void anUpgradeWakesASleepingMachine() {
        lists.upgrades().add("test", "test:big", 0, () -> UpgradeType.of("big").change(UpgradeType.CAPACITY, 100));
        Host furnace = asleep();
        int before = furnace.recipeAsks;

        assertThat(blocks.addUpgrade(at(0), "big", pocket()).isSuccess()).isTrue();
        run(1_000);

        assertThat(furnace.recipeAsks).isGreaterThan(before);
    }

    @Test
    void aChangeToAnAddonListWakesASleepingMachine() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(500, List.of()));
        furnace.inputs.add("dirt");
        run(1_000);
        int before = furnace.recipeAsks;
        run(1_000);
        assertThat(furnace.recipeAsks).isEqualTo(before);

        addPressing("test:dirt", "dirt", 1, 1);
        run(1_000);

        assertThat(furnace.outputs).containsExactly("bar");
    }

    @Test
    void aSleepingMachineLooksAgainAfterAMinute() {
        Host furnace = asleep();
        // Something no stamp sees, like an item that a material is newly linked to.
        furnace.contents = new Recipe<>(List.of(), List.of("bar"), 500);

        run(50_000);
        assertThat(furnace.outputs).isEmpty();

        run(12_000);
        assertThat(furnace.outputs).isNotEmpty();
    }

    @Test
    void aMachineThatCannotTellWhetherItsItemsChangedNeverSleeps() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(500, List.of()));
        furnace.untold = true;

        run(1_000);

        assertThat(furnace.recipeAsks).isGreaterThan(5);
    }

    @Test
    void anUpgradeForEnergyMakesAJobCostLessAndTheJobKeepsItsPrice() {
        lists.upgrades()
                .add("test", "test:saver", 0, () -> UpgradeType.of("saver").change(UpgradeType.ENERGY, -20));
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of("saver")));
        furnace.inputs.add("ore");
        run(50);

        assertThat(readout(0).jobJoules()).isEqualTo(400);
        blocks.removeUpgrade(at(0), 0, pocket());
        assertThat(readout(0).jobJoules()).isEqualTo(400);
    }

    @Test
    void anUpgradeForCapacityMakesTheBufferLargerAndTakingItOutKeepsTheEnergy() {
        lists.upgrades().add("test", "test:big", 0, () -> UpgradeType.of("big").change(UpgradeType.CAPACITY, 100));
        load(0, BlockKind.MACHINE, FURNACE, furnaceWith(2_000, List.of("big")));
        run(50);
        assertThat(readout(0).capacity()).isEqualTo(2_000);

        blocks.removeUpgrade(at(0), 0, pocket());
        run(50);

        assertThat(readout(0).capacity()).isEqualTo(1_000);
        assertThat(readout(0).energy()).isEqualTo(2_000);
    }

    @Test
    void anUpgradeFollowsItsAddonAsItComesAndGoes() {
        load(0, BlockKind.MACHINE, FURNACE, furnaceWith(0, List.of("big")));
        run(50);
        assertThat(readout(0).capacity()).isEqualTo(1_000);

        var added = lists.upgrades()
                .add("test", "test:big", 0, () -> UpgradeType.of("big").change(UpgradeType.CAPACITY, 100));
        assertThat(readout(0).capacity()).isEqualTo(2_000);

        added.close();
        assertThat(readout(0).capacity()).isEqualTo(1_000);
    }

    @Test
    void stackedEnergyUpgradesNeverMakeAJobFree() {
        lists.upgrades()
                .add("test", "test:saver", 0, () -> UpgradeType.of("saver").change(UpgradeType.ENERGY, -20));
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, Collections.nCopies(10, "saver")));
        furnace.inputs.add("ore");
        run(50);

        assertThat(readout(0).jobJoules()).isEqualTo(50);
    }

    @Test
    void aBufferAboveItsSizeSurvivesUpgradesGoingInAndOutAndARestart() {
        addBiggerTanks();
        load(0, BlockKind.MACHINE, FURNACE, furnaceWith(2_000, List.of("big")));
        run(50);

        for (int i = 0; i < 20; i++) {
            blocks.removeUpgrade(at(0), 0, pocket());
            run(50);
            blocks.addUpgrade(at(0), "big", pocket());
            run(50);
        }
        assertThat(readout(0).energy()).isEqualTo(2_000);
        blocks.removeUpgrade(at(0), 0, pocket());
        load(1, BlockKind.MACHINE, FURNACE, blocks.unload(at(0)));
        run(50);

        assertThat(readout(1).energy()).isEqualTo(2_000);
        assertThat(readout(1).capacity()).isEqualTo(1_000);
    }

    @Test
    void aTankAboveItsSizeSurvivesUpgradesGoingInAndOutAndARestart() {
        addBiggerTanks();
        addLate();
        addWasher(1_000, 100);
        Host host =
                load(0, BlockKind.MACHINE, WASHER, washer(List.of("big"), List.of(tank(true, "test:water", 1_800))));

        for (int i = 0; i < 20; i++) {
            blocks.removeUpgrade(at(0), 0, pocket());
            run(50);
            blocks.addUpgrade(at(0), "big", pocket());
            run(50);
        }
        assertThat(tanksOf(host)).isEqualTo(List.of(tank(true, "test:water", 1_800)));
        blocks.removeUpgrade(at(0), 0, pocket());
        Host again = load(1, BlockKind.MACHINE, WASHER, blocks.unload(at(0)));
        run(50);
        // A job uses the tank above its size: it takes its 40 and leaves the rest.
        lists.contentEnergies().add("test", "test:water", 0, () -> ContentEnergy.of(10));
        lists.contentEnergies().add("test", "test:mud", 0, () -> ContentEnergy.of(20));
        addWashing("technicalcore", "technicalcore:wash", List.of(new RecipeType.Ingredient("dirt", 1)), 40);
        again.inputs.add("dirt");
        run(50);

        assertThat(tanksOf(again).getFirst()).isEqualTo(tank(true, "test:water", 1_760));
    }

    @Test
    void breakingAMachineAboveItsSizeGivesNothingExtra() {
        addBiggerTanks();
        load(0, BlockKind.MACHINE, FURNACE, furnaceWith(2_000, List.of("big")));
        run(50);
        blocks.removeUpgrade(at(0), 0, pocket());
        run(50);

        var removed = blocks.remove(at(0)).orElseThrow();

        assertThat(removed.drops()).isEmpty();
        assertThat(removed.item()).isEmpty();
        assertThat(removed.energyLost()).isEqualTo(2_000);
    }

    @Test
    void aMachineSlowedBelowOneWattStillWorks() {
        lists.machines()
                .add(
                        "test",
                        "test:weak",
                        0,
                        () -> MachineType.of("Furnace", List.of(MachineType.Tier.of(1_000, 5, Map.of())), 1));
        lists.upgrades()
                .add("test", "test:slow", 0, () -> UpgradeType.of("slow").change(UpgradeType.SPEED, -90));
        Host weak = load(0, BlockKind.MACHINE, "test:weak", typed("test:weak", furnaceWith(1_000, List.of("slow"))));
        weak.inputs.add("ore");

        run(3_000);

        assertThat(readout(0).watts()).isEqualTo(1);
        assertThat(readout(0).paidJoules()).isPositive();
    }

    @Test
    void upgradesNeverGiveMoreJobsThanATierMayHave() {
        lists.upgrades()
                .add("test", "test:many", 0, () -> UpgradeType.of("many").change(UpgradeType.JOBS, 100));
        lists.upgrades()
                .add("test", "test:dear", 0, () -> UpgradeType.of("dear").change(UpgradeType.ENERGY, 900));
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(10_000_000, List.of("many", "dear")));
        for (int i = 0; i < 70; i++) {
            furnace.inputs.add("ore");
        }

        run(70 * 50);

        assertThat(furnace.inputs).hasSize(6);
        assertThat(readout(0).jobJoules()).isEqualTo(64 * 5_000);
    }

    @Test
    void takingOutAJobsUpgradeLetsTheRunningJobsFinishAndStartsNoNewOne() {
        lists.upgrades()
                .add("test", "test:jobs", 0, () -> UpgradeType.of("jobs").change(UpgradeType.JOBS, 1));
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(100_000, List.of("jobs")));
        furnace.inputs.addAll(List.of("ore", "ore", "ore"));
        run(100);
        assertThat(furnace.inputs).hasSize(1);
        assertThat(readout(0).watts()).isEqualTo(1_000);

        blocks.removeUpgrade(at(0), 0, pocket());
        run(500);

        assertThat(furnace.inputs).hasSize(1);
        assertThat(readout(0).jobJoules()).isEqualTo(1_000);
        run(1_000);
        assertThat(furnace.outputs).hasSize(2);
        run(2_000);
        assertThat(furnace.outputs).hasSize(3);
    }

    private static SavedData typed(String type, SavedData saved) {
        Map<String, Object> values = new HashMap<>(saved.values());
        values.put("Type", type);
        return new SavedData(saved.version(), values);
    }

    private static MachineActions.Purse<String> pocket() {
        return new MachineActions.Purse<>() {
            @Override
            public void give(String stack) {}

            @Override
            public void giveNew(String item) {}

            @Override
            public Optional<List<String>> take(Map<String, Integer> items) {
                return Optional.of(List.copyOf(items.keySet()));
            }
        };
    }

    private int millisToSmelt(List<String> upgrades) {
        blocks = fresh();
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, upgrades));
        furnace.inputs.add("ore");
        int millis = 0;
        while (furnace.outputs.isEmpty() && millis < 10_000) {
            run(50);
            millis += 50;
        }
        return millis;
    }

    @Test
    void addonCodeThatOverflowsStopsOnlyItsOwnBlock() {
        lists.sources()
                .add(
                        "late",
                        "late:bad",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 1_000)
                                .capacity(1_000)
                                .rule(view -> {
                                    throw new StackOverflowError();
                                }));
        load(5, BlockKind.SOURCE, "late:bad", null);
        Host generator = load(0, BlockKind.SOURCE, GENERATOR, null);
        load(1, BlockKind.LINE, CABLE, null);
        Host furnace = load(2, BlockKind.MACHINE, FURNACE, null);
        generator.fuel = 1;
        furnace.inputs.add("ore");

        run(4_000);

        assertThat(events).filteredOn(MachineStopped.class::isInstance).hasSize(1);
        assertThat(furnace.outputs).containsExactly("bar");
    }

    @Test
    void aBlockThatCannotBeLoadedAgainIsOffAndKeepsItsOwnerWhileTheOthersFollow() {
        Subscription added = lists.stores()
                .add("late", "late:battery", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 2_000));
        load(0, BlockKind.STORE, "late:battery", null);
        load(1, BlockKind.STORE, "late:battery", null);
        blocks.own(at(0), PLAYER);
        blocks.own(at(1), PLAYER);
        run(50);

        added.close();
        log.warnFails = true;
        run(50);

        for (int x = 0; x < 2; x++) {
            assertThat(blocks.access(at(x)).owner()).isEqualTo(PLAYER);
            assertThat(blocks.readout(at(x)).orElseThrow().state()).isEqualTo(Readout.State.UNREADABLE);
        }
        log.warnFails = false;
        lists.stores().add("late", "late:battery", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 2_000));
        run(50);
        assertThat(blocks.readout(at(0)).orElseThrow().state()).isNotEqualTo(Readout.State.UNREADABLE);
        assertThat(blocks.access(at(0)).owner()).isEqualTo(PLAYER);
    }

    @Test
    void aBlockThatCannotBeSavedStillFollowsItsListAndIsSavedLater() {
        Subscription added = lists.stores()
                .add("late", "late:battery", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 2_000));
        Host battery = load(0, BlockKind.STORE, "late:battery", block("late:battery", Map.of("Energy", 500_000L)));
        load(1, BlockKind.LINE, CABLE, null);
        load(2, BlockKind.MACHINE, FURNACE, null).inputs.add("ore");
        run(200);
        long held = blocks.readout(at(0)).orElseThrow().energy();

        battery.unsavable = true;
        added.close();
        blocks.step(50);

        assertThat(blocks.readout(at(0)).orElseThrow().state()).isEqualTo(Readout.State.TYPE_MISSING);
        battery.unsavable = false;
        blocks.saveAll();
        assertThat(held).isLessThan(500_000);
        assertThat((Long) battery.saved.values().get("Energy")).isEqualTo(held);
    }

    @Test
    void aBlockPlacedWhileItsAddonIsMissingKeepsWhoPlacedIt() {
        List<Late> placed = List.of(
                new Late(BlockKind.STORE, "late:battery", null),
                new Late(BlockKind.SOURCE, "late:generator", null),
                new Late(BlockKind.CONVERTER, "late:converter", null),
                new Late(BlockKind.TANK, "late:tank", null),
                new Late(BlockKind.PIPE, "late:pipe", null),
                new Late(BlockKind.MACHINE, "late:machine", null));
        List<Host> hosts = new ArrayList<>();
        for (int i = 0; i < placed.size(); i++) {
            hosts.add(load(i * 2, placed.get(i).kind(), placed.get(i).type(), null));
            blocks.own(at(i * 2), PLAYER);
        }

        blocks = fresh();
        addLate();
        lists.machines().add("late", "late:machine", 0, () -> furnace(500));
        for (int i = 0; i < placed.size(); i++) {
            load(i * 2, placed.get(i).kind(), placed.get(i).type(), hosts.get(i).saved);

            assertThat(blocks.access(at(i * 2)).owner())
                    .as(placed.get(i).type())
                    .isEqualTo(PLAYER);
            assertThat(blocks.readout(at(i * 2)).orElseThrow().state())
                    .as(placed.get(i).type())
                    .isNotIn(Readout.State.TYPE_MISSING, Readout.State.UNREADABLE);
        }
    }

    private static final PlayerId STRANGER = PlayerId.of(new UUID(3, 4));

    @Test
    void aBlockWhoseDataCannotBeReadIsForAdminsOnly() {
        SavedData newer = new SavedData(99, Map.of("Secret", 1));
        Map<String, BlockKind> kinds = Map.of(
                BATTERY,
                BlockKind.STORE,
                GENERATOR,
                BlockKind.SOURCE,
                FURNACE,
                BlockKind.MACHINE,
                "late:engine",
                BlockKind.SOURCE,
                "late:converter",
                BlockKind.CONVERTER,
                "late:pipe",
                BlockKind.PIPE,
                "late:tank",
                BlockKind.TANK);
        addLate();
        kinds.forEach((type, kind) -> {
            load(0, kind, type, newer);
            blocks.own(at(0), STRANGER);
            Access access = blocks.access(at(0));

            assertThat(List.of(
                            access.use(STRANGER, false),
                            access.change(STRANGER, false),
                            access.breakBlock(STRANGER, false),
                            access.breakBlock(null, false)))
                    .as(type)
                    .allSatisfy(result -> assertThat(result.error().code()).isEqualTo("Machine.Unreadable"));
            assertThat(access.use(STRANGER, true).isSuccess()).as(type).isTrue();
            assertThat(access.change(STRANGER, true).isSuccess()).as(type).isTrue();
            assertThat(access.breakBlock(STRANGER, true).isSuccess()).as(type).isTrue();
            assertThat(blocks.setPrivate(at(0), false)).as(type).isFalse();
            assertThat(blocks.remove(at(0)).orElseThrow().item()).as(type).contains(newer);
        });
    }

    @Test
    void aBlockWithoutItsAddonBelongsToWhoeverPlacesItsOldItem() {
        lateKinds().forEach((type, late) -> {
            load(0, late.kind(), type, late.saved());
            blocks.own(at(0), PLAYER);
            assertThat(blocks.access(at(0))).as(type).isEqualTo(new Access(PLAYER, false));

            SavedData disk = blocks.unload(at(0));
            load(0, late.kind(), type, disk);

            assertThat(blocks.access(at(0))).as(type).isEqualTo(new Access(PLAYER, false));
            assertThat(disk).as(type).isEqualTo(owned(late.saved(), PLAYER, false));
            blocks.remove(at(0));
        });
    }

    /** How the game places an item that keeps data: an empty block first, then the one from the item. */
    @Test
    void anOldItemPlacedOverItsEmptyBlockWithoutTheAddonGetsThePlacer() {
        lateKinds().forEach((type, late) -> {
            load(0, late.kind(), type, null);
            blocks.own(at(0), PLAYER);

            SavedData next = blocks.replace(at(0), late.kind(), type, late.saved());
            blocks.remove(at(0));
            load(0, late.kind(), type, next);

            assertThat(blocks.access(at(0))).as(type).isEqualTo(new Access(PLAYER, false));
            assertThat(next).as(type).isEqualTo(owned(late.saved(), PLAYER, false));
            blocks.remove(at(0));
        });
    }

    @Test
    void aBlockThatCannotBeLoadedAgainLeavesTheOthersRunning() {
        Subscription added = lists.stores()
                .add("late", "late:battery", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 2_000));
        load(5, BlockKind.STORE, "late:battery", null);
        blocks.own(at(5), PLAYER);
        Host generator = load(0, BlockKind.SOURCE, GENERATOR, null);
        load(1, BlockKind.LINE, CABLE, null);
        load(2, BlockKind.STORE, BATTERY, null);
        generator.fuel = 100;
        run(50);
        long before = energyAt(2);

        added.close();
        log.warnFails = true;
        log.nextErrorFails = true;
        run(1_000);

        assertThat(energyAt(2)).isGreaterThan(before);
        assertThat(blocks.access(at(5)).owner()).isEqualTo(PLAYER);
        assertThat(blocks.readout(at(5)).orElseThrow().state()).isEqualTo(Readout.State.UNREADABLE);
    }

    private Map<String, Late> lateKinds() {
        PlayerId old = STRANGER;
        return Map.of(
                "late:battery",
                        new Late(
                                BlockKind.STORE,
                                "late:battery",
                                MachineFormats.BATTERY.write(
                                        new MachineBlock<>("late:battery", new Access(old, true), 700L))),
                "late:generator",
                        new Late(
                                BlockKind.SOURCE,
                                "late:generator",
                                MachineFormats.GENERATOR.write(new MachineBlock<>(
                                        "late:generator", new Access(old, true), new GeneratorData(700, 0, 0)))),
                "late:converter",
                        new Late(
                                BlockKind.CONVERTER,
                                "late:converter",
                                ConverterSave.FORMAT.write(new MachineBlock<>(
                                        "late:converter",
                                        new Access(old, true),
                                        new ConverterSave(false, new ConverterData(5, 0))))),
                "late:pipe",
                        new Late(
                                BlockKind.PIPE,
                                "late:pipe",
                                PipeSave.FORMAT.write(
                                        new MachineBlock<>("late:pipe", new Access(old, true), PipeSave.NEW))),
                "late:tank",
                        new Late(
                                BlockKind.TANK,
                                "late:tank",
                                TankData.FORMAT.write(
                                        new MachineBlock<>("late:tank", new Access(old, true), TankData.EMPTY))));
    }

    private static SavedData owned(SavedData saved, PlayerId owner, boolean closed) {
        Map<String, Object> values = new HashMap<>(saved.values());
        values.put("Owner", owner.toString());
        values.put("Private", closed);
        return new SavedData(saved.version(), values);
    }

    private PlacedBlocks<String> fresh() {
        return new PlacedBlocks<>("world", "", lists, items, bus, log);
    }

    @Test
    void aRecipeThatTakesContentsDoesNotRunInAMachineWithoutTanks() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        furnace.inputs.add("ore");
        furnace.contents = new Recipe<>(
                List.of("ore"),
                List.of("bar"),
                500,
                List.of(),
                furnace.benchRank,
                List.of(new ContentAmount("technicalcore:liquids", "test:water", 10)),
                List.of());

        run(1_000);

        assertThat(furnace.inputs).containsExactly("ore");
        assertThat(furnace.outputs).isEmpty();
    }

    @Test
    void aRecipeThatOnlyPoursDoesNotStartInAMachineWithoutTanks() {
        Host furnace = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        furnace.inputs.add("ore");
        furnace.contents = new Recipe<>(
                List.of("ore"),
                List.of("bar"),
                500,
                List.of(),
                furnace.benchRank,
                List.of(),
                List.of(new net.ofatech.technicalcore.domain.liquid.MachineTanks.Output(
                        "technicalcore:liquids", new TankData("test:water", 10))));

        run(1_000);

        assertThat(furnace.inputs).containsExactly("ore");
        assertThat(furnace.outputs).isEmpty();
        assertThat(blocks.readout(at(0)).orElseThrow().state()).isEqualTo(Readout.State.OUTPUT_FULL);
    }

    private static final String WASHER = "test:washer";
    private static final String LIQUIDS = "technicalcore:liquids";
    private static final String NO_TANK = "technicalcore.machine.noTank";

    private void addWasher(long in, long out) {
        lists.machines()
                .add(
                        "late",
                        WASHER,
                        0,
                        () -> MachineType.of(
                                        "Furnace",
                                        List.of(
                                                MachineType.Tier.of(1_000, 500, Map.of()),
                                                MachineType.Tier.of(1_000, 500, Map.of("big", 1))),
                                        1)
                                .tanks(List.of(
                                        new MachineType.TankSlot(true, LIQUIDS, in),
                                        new MachineType.TankSlot(false, LIQUIDS, out))));
    }

    private static Map<String, Object> tank(boolean input, String content, long amount) {
        Map<String, Object> saved = new HashMap<>(
                Map.of("Input", input, "Index", 0, "Kind", LIQUIDS, "Content", content, "Amount", amount));
        // Water is worth something, as in the game. Mud that a job poured has its own.
        if (content.equals("test:water")) {
            saved.put("Worth", 10L);
        }
        return saved;
    }

    private static SavedData washer(List<String> upgrades, List<Map<String, Object>> tanks) {
        Map<String, Object> values = new HashMap<>(furnaceWith(1_000, upgrades).values());
        values.put("Type", WASHER);
        values.put("Tanks", tanks);
        return new SavedData(11, values);
    }

    private static Recipe<String> washing(Host host) {
        return new Recipe<>(
                List.of("ore"),
                List.of("bar"),
                500,
                List.of(),
                host.benchRank,
                List.of(new ContentAmount(LIQUIDS, "test:water", 40)),
                List.of(new net.ofatech.technicalcore.domain.liquid.MachineTanks.Output(
                        LIQUIDS, new TankData("test:mud", 30))));
    }

    /** Water and mud, in the tanks and in the jobs, counted in jobs done and not done. */
    private static long washes(SavedData saved) {
        long total = 0;
        for (Object each : (List<?>) saved.values().getOrDefault("Tanks", List.of())) {
            Map<?, ?> tank = (Map<?, ?>) each;
            total += ((Number) tank.get("Amount")).longValue() * ("test:water".equals(tank.get("Content")) ? 3 : 4);
        }
        // 40 water become 30 mud: both count 120.
        return total + 120L * ((List<?>) saved.values().getOrDefault("Jobs", List.of())).size();
    }

    @Test
    void everySaveOfAMachineWithTanksHoldsEveryContentExactlyOnce() {
        addWasher(1_000, 1_000);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(tank(true, "test:water", 80))));
        host.inputs.addAll(List.of("ore", "ore"));
        host.contents = washing(host);
        List<SavedData> saves = new ArrayList<>();

        for (int i = 0; i < 200; i++) {
            blocks.step(50);
            saves.add(host.saved);
            if (host.outputs.size() == 2) {
                break;
            }
        }

        assertThat(host.outputs).hasSize(2);
        // A stop can fall between any two saves. Each one alone must add up.
        assertThat(saves)
                .filteredOn(java.util.Objects::nonNull)
                .isNotEmpty()
                .allSatisfy(save -> assertThat(washes(save)).isEqualTo(240));
        assertThat((List<?>) host.saved.values().get("Tanks")).isEqualTo(List.of(tank(false, "test:mud", 60)));
    }

    private void addWashing(String mod, String id, List<RecipeType.Ingredient> items, long water) {
        RecipeType recipe = washingType(items, water, 30);
        lists.recipes().add(mod, id, 0, () -> recipe);
    }

    /** 0 of either means the recipe has none of it. */
    private static RecipeType washingType(List<RecipeType.Ingredient> items, long water, long mud) {
        return new RecipeType(
                "Furnace",
                500,
                items,
                List.of(new RecipeType.Result("bar", 1, 1_000)),
                water == 0 ? List.of() : List.of(new ContentAmount(LIQUIDS, "test:water", water)),
                mud == 0 ? List.of() : List.of(new ContentAmount(LIQUIDS, "test:mud", mud)));
    }

    @ParameterizedTest
    @CsvSource({"40, 0", "0, 30"})
    void theListOfTheApiTakesARecipeWithContentsFromAnyMod(long water, long mud) {
        var dirt = List.of(new RecipeType.Ingredient("dirt", 1));

        lists.recipes().add("late", "late:wash", 0, () -> washingType(dirt, water, mud));

        assertThat(lists.runnableRecipes()).containsOnlyKeys("late:wash");
    }

    @ParameterizedTest
    @CsvSource({"technicalcore:wash", "TechnicalCore:wash"})
    void onlyTechnicalCoreAddsRecipesUnderItsName(String id) {
        var dirt = List.of(new RecipeType.Ingredient("dirt", 1));

        lists.recipes().add("late", id, 0, () -> washingType(dirt, 0, 30));

        assertThat(lists.recipes().all()).isEmpty();
    }

    @Test
    void aRecipeOfTheTableOverAListedOneIsNotRun() {
        var dirt = List.of(new RecipeType.Ingredient("dirt", 1));
        lists.recipes().add("late", "late:wash", 0, () -> washingType(dirt, 0, 30));
        clashes.<RecipeType>table("technicalcore:recipes", Text.key("test", "test"))
                .put("other", "late:wash", 1, washingType(dirt, 0, 40));

        assertThat(lists.runnableRecipes()).isEmpty();
    }

    @Test
    void aRecipeWithContentsPutStraightIntoTheTableIsNotRun() {
        addWasher(1_000, 1_000);
        var dirt = List.of(new RecipeType.Ingredient("dirt", 1));
        clashes.<RecipeType>table("technicalcore:recipes", Text.key("test", "test"))
                .put("late", "late:sneak", 0, washingType(dirt, 0, 30));
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of()));
        host.inputs.add("dirt");

        run(5_000);

        assertThat(host.outputs).isEmpty();
        assertThat(log.lines).filteredOn(line -> line.contains("late:sneak")).hasSize(1);
        MachineType washer = lists.machines().find(WASHER).orElseThrow();
        assertThat(ListedRecipes.candidates(
                        lists,
                        washer,
                        (what, stack) -> true,
                        host,
                        new BlockHost.Tanks(100, Set.of()),
                        results -> true))
                .isEmpty();
    }

    @Test
    void pipesBringNothingForARecipeTheMachineRefuses() {
        addWasher(1_000, 1_000);
        var dirt = List.of(new RecipeType.Ingredient("dirt", 1));
        lists.recipes().add("technicalcore", "technicalcore:wet", 0, () -> washingType(dirt, 40, 30));
        lists.recipes()
                .add(
                        "technicalcore",
                        "technicalcore:dry",
                        0,
                        () -> washingType(List.of(new RecipeType.Ingredient("ore", 1)), 0, 30));
        MachineType washer = lists.machines().find(WASHER).orElseThrow();

        assertThat(ListedRecipes.candidates(
                        lists,
                        washer,
                        (what, stack) -> true,
                        new Host(),
                        new BlockHost.Tanks(100, Set.of("technicalcore:wet")),
                        results -> true))
                .extracting(PipeRecipes.Candidate::id)
                .containsExactly("technicalcore:dry");
    }

    @ParameterizedTest
    @CsvSource({
        // Too much poured, at an ordinary and at the highest value.
        "0, 100, 0",
        "0, 1000000, 0",
        // The saver upgrade makes the job cheaper than what it pours.
        "0, 15, 1"
    })
    void aRecipeThatWouldGiveMoreEnergyThanItTakesHidesNoOtherAndSaysSo(long waterWorth, long mudWorth, int saver) {
        if (waterWorth > 0) {
            lists.contentEnergies().add("test", "test:water", 0, () -> ContentEnergy.of(waterWorth));
        }
        if (mudWorth > 0) {
            lists.contentEnergies().add("test", "test:mud", 0, () -> ContentEnergy.of(mudWorth));
        }
        lists.upgrades()
                .add("test", "test:saver", 0, () -> UpgradeType.of("saver").change(UpgradeType.ENERGY, -20));
        addWasher(1_000, 1_000);
        var dirt = new RecipeType.Ingredient("dirt", 1);
        addWashing("technicalcore", "technicalcore:wash", List.of(dirt, dirt), waterWorth > 0 ? 40 : 0);
        Map<String, Object> water = new HashMap<>(tank(true, "test:water", 40));
        water.put("Worth", waterWorth);
        List<String> upgrades = saver == 1 ? List.of("saver") : List.of();
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(upgrades, List.of(water)));
        host.full = true;
        host.inputs.addAll(List.of("dirt", "dirt"));

        run(500);

        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isEqualTo("technicalcore.machine.tooMuchEnergy");
        assertThat(log.lines)
                .filteredOn(line -> line.contains("technicalcore:wash") && line.contains("more energy"))
                .hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({"0, false", "1, false", "1000, true"})
    void aRecipeMayNotMakeAFuelFromLessThanItsHeatingValue(long mudWorth, boolean boughtCheap) {
        heating.put("test:mud", 100.0);
        lists.contentEnergies().add("test", "test:water", 0, () -> ContentEnergy.of(mudWorth == 1000 ? 200_000 : 1));
        if (mudWorth > 0) {
            lists.contentEnergies().add("test", "test:mud", 0, () -> ContentEnergy.of(mudWorth));
        }
        addWasher(1_000, 1_000);
        var dirt = new RecipeType.Ingredient("dirt", 1);
        addWashing("technicalcore", "technicalcore:wash", List.of(dirt, dirt), 40);
        Map<String, Object> water = new HashMap<>(tank(true, "test:water", 40));
        water.put("Worth", mudWorth == 1000 ? 200_000L : 1L);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(water)));
        host.full = true;
        host.inputs.addAll(List.of("dirt", "dirt"));

        run(500);

        assertThat("technicalcore.machine.tooMuchEnergy"
                        .equals(blocks.readout(at(0)).orElseThrow().reason()))
                .isEqualTo(!boughtCheap);
    }

    @Test
    void aRefusedRecipeLeavesTheBenchRecipeToRun() {
        lists.contentEnergies().add("test", "test:mud", 0, () -> ContentEnergy.of(100));
        addWasher(1_000, 1_000);
        var ore = new RecipeType.Ingredient("ore", 1);
        addWashing("technicalcore", "technicalcore:wash", List.of(ore, ore), 0);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of()));
        host.inputs.addAll(List.of("ore", "ore"));

        run(10_000);

        assertThat(host.outputs).containsExactly("bar", "bar");
        assertThat(host.saved.values()).doesNotContainKey("Tanks");
    }

    @ParameterizedTest
    @CsvSource({"40, 0", "0, 30"})
    void eachSideOfARecipeNeedsItsOwnTank(long water, long mud) {
        RecipeType oneSide = washingType(List.of(new RecipeType.Ingredient("dirt", 1)), water, mud);

        assertThat(ListedRecipes.hasTanksFor(furnace(500), oneSide, 100)).isFalse();
    }

    @Test
    void aGasRecipeDoesNotFitALiquidTankAndTwoContentsDoNotShareOne() {
        var gas = new ContentAmount("technicalcore:gases", "test:steam", 10);
        MachineType wet = furnace(500)
                .tanks(List.of(
                        new MachineType.TankSlot(true, LIQUIDS, 1_000), new MachineType.TankSlot(true, LIQUIDS, 10)));
        List<RecipeType.Result> bar = List.of(new RecipeType.Result("bar", 1, 1_000));
        var two =
                List.of(new ContentAmount(LIQUIDS, "test:water", 1_000), new ContentAmount(LIQUIDS, "test:oil", 1_000));

        assertThat(ListedRecipes.hasTanksFor(
                        wet, new RecipeType("Furnace", 1, List.of(), bar, List.of(gas), List.of()), 100))
                .isFalse();
        assertThat(ListedRecipes.hasTanksFor(wet, new RecipeType("Furnace", 1, List.of(), bar, two, List.of()), 100))
                .isFalse();
    }

    @Test
    void theLargestPouredContentGetsTheLargestTank() {
        MachineType two = furnace(500)
                .tanks(List.of(
                        new MachineType.TankSlot(false, LIQUIDS, 10), new MachineType.TankSlot(false, LIQUIDS, 1_000)));
        var made = List.of(new ContentAmount(LIQUIDS, "test:oil", 10), new ContentAmount(LIQUIDS, "test:mud", 1_000));

        assertThat(ListedRecipes.couldPour(
                        two,
                        made.stream()
                                .map(each -> new net.ofatech.technicalcore.domain.liquid.MachineTanks.Output(
                                        each.kind(), new TankData(each.content(), each.amount())))
                                .toList(),
                        100))
                .isTrue();
    }

    @Test
    void aKindOfContentNobodyAddedIsSaidOnce() {
        lists.recipes()
                .add(
                        "technicalcore",
                        "technicalcore:odd",
                        0,
                        () -> new RecipeType(
                                "Furnace",
                                1,
                                List.of(),
                                List.of(),
                                List.of(new ContentAmount("test:plasma", "test:x", 1)),
                                List.of(new ContentAmount("test:plasma", "test:y", 1))));

        lists.runnableRecipes();
        lists.runnableRecipes();

        assertThat(log.lines).filteredOn(line -> line.contains("test:plasma")).hasSize(1);
    }

    @Test
    void aListedRecipeTakesFromTheTanksAndPoursAtThisRunsValue() {
        lists.contentEnergies().add("test", "test:mud", 0, () -> ContentEnergy.of(5));
        lists.contentEnergies().add("test", "test:water", 0, () -> ContentEnergy.of(20));
        addWasher(1_000, 1_000);
        addWashing("technicalcore", "technicalcore:wash", List.of(new RecipeType.Ingredient("ore", 1)), 40);
        Map<String, Object> water = new HashMap<>(tank(true, "test:water", 40));
        water.put("Worth", 20L);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(water)));
        host.inputs.add("ore");

        run(5_000);

        assertThat(host.outputs).containsExactly("bar");
        Map<String, Object> mud = new HashMap<>(tank(false, "test:mud", 30));
        mud.put("Worth", 5L);
        assertThat((List<?>) host.saved.values().get("Tanks")).isEqualTo(List.of(mud));
    }

    @Test
    void aRecipeWithLiquidsOnlyRunsWithEmptyInputSlots() {
        addWasher(1_000, 1_000);
        addWashing("technicalcore", "technicalcore:boil", List.of(), 40);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(tank(true, "test:water", 40))));

        run(5_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aRecipeWhoseLiquidIsNotThereHidesNoOtherRecipe() {
        addWasher(1_000, 1_000);
        addWashing("technicalcore", "technicalcore:wash", List.of(new RecipeType.Ingredient("ore", 1)), 40);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(tank(true, "test:water", 39))));
        host.inputs.add("ore");

        run(5_000);

        // The bench's own recipe for ore.
        assertThat(host.outputs).containsExactly("bar");
        assertThat((List<?>) host.saved.values().get("Tanks")).isEqualTo(List.of(tank(true, "test:water", 39)));
    }

    @Test
    void aRecipeForTanksTheMachineDoesNotHaveHidesNothingAndGetsNoItems() {
        addWashing("technicalcore", "technicalcore:wash", List.of(new RecipeType.Ingredient("ore", 1)), 0);
        Host host = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        host.inputs.add("ore");

        run(5_000);

        assertThat(host.outputs).containsExactly("bar");
        MachineType furnace = lists.machines().find(FURNACE).orElseThrow();
        assertThat(ListedRecipes.candidates(
                        lists,
                        furnace,
                        (what, stack) -> true,
                        host,
                        new BlockHost.Tanks(100, Set.of()),
                        results -> true))
                .isEmpty();
    }

    @Test
    void aRecipeThatCannotPourDoesNotOutrankTheBench() {
        var ore = new RecipeType.Ingredient("ore", 1);
        addWashing("technicalcore", "technicalcore:wash", List.of(ore, ore), 0);
        Host host = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        host.inputs.addAll(List.of("ore", "ore"));

        run(5_000);

        assertThat(host.outputs).isNotEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        // The liquid counts as one more ingredient, and as one more that is named exactly.
        "1, 5",
        "2, 1"
    })
    void aLiquidCountsInTheRankOfARecipe(int ingredients, int exact) {
        addWasher(1_000, 1_000);
        addWashing("technicalcore", "technicalcore:wash", List.of(new RecipeType.Ingredient("ore", 1)), 40);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(tank(true, "test:water", 40))));
        host.benchRank = new Recipe.Rank(ingredients, exact, "a");
        host.inputs.add("ore");

        run(5_000);

        assertThat((List<?>) host.saved.values().get("Tanks")).isEqualTo(List.of(tank(false, "test:mud", 30)));
    }

    @Test
    void aMachineNeedsAnInputTankForEachLiquidTakenAndAnOutputTankForEachPoured() {
        MachineType machine = furnace(500)
                .tanks(List.of(
                        new MachineType.TankSlot(true, LIQUIDS, 100), new MachineType.TankSlot(false, LIQUIDS, 50)));
        var water = new ContentAmount(LIQUIDS, "test:water", 1_000);
        var oil = new ContentAmount(LIQUIDS, "test:oil", 1);
        List<RecipeType.Result> none = List.of();
        BiFunction<List<ContentAmount>, List<ContentAmount>, Boolean> runs = (used, made) ->
                ListedRecipes.hasTanksFor(machine, new RecipeType("Furnace", 500, List.of(), none, used, made), 1_000);

        assertThat(runs.apply(List.of(water), List.of(oil))).isTrue();
        assertThat(runs.apply(List.of(water, oil), List.of(oil))).isFalse();
        // Ten times the tank is the most that upgrades give.
        assertThat(runs.apply(List.of(new ContentAmount(LIQUIDS, "test:water", 1_001)), List.of(oil)))
                .isFalse();
        // The larger tank is on the input side only.
        assertThat(runs.apply(List.of(oil), List.of(water))).isFalse();
    }

    private void addBiggerTanks() {
        lists.upgrades().add("test", "test:big", 0, () -> UpgradeType.of("big").change(UpgradeType.CAPACITY, 100));
    }

    @Test
    void aRecipeThatNeedsALargerTankThanNowHidesNoOtherRecipe() {
        addWasher(1_000, 20);
        var ore = new RecipeType.Ingredient("ore", 1);
        addWashing("technicalcore", "technicalcore:wash", List.of(ore, ore), 40);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(tank(true, "test:water", 40))));
        host.inputs.addAll(List.of("ore", "ore"));

        run(10_000);

        assertThat(host.outputs).containsExactly("bar", "bar");
        assertThat((List<?>) host.saved.values().get("Tanks")).isEqualTo(List.of(tank(true, "test:water", 40)));
    }

    @ParameterizedTest
    @CsvSource({
        // The output tank is too small, then the input tank.
        "1000, 20, 40",
        "30, 1000, 30"
    })
    void aRecipeThatOnlyNeedsALargerTankSaysSoUntilOneIsThere(long in, long out, long water) {
        addBiggerTanks();
        addWasher(in, out);
        addWashing("technicalcore", "technicalcore:wash", List.of(new RecipeType.Ingredient("dirt", 1)), 40);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(tank(true, "test:water", water))));
        host.inputs.add("dirt");

        run(5_000);

        assertThat(host.inputs).containsExactly("dirt");
        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isEqualTo("technicalcore.machine.tankTooSmall");
    }

    @Test
    void anUpgradeThatMakesTheTankLargeEnoughLetsTheRecipeRun() {
        addBiggerTanks();
        addWasher(1_000, 20);
        addWashing("technicalcore", "technicalcore:wash", List.of(new RecipeType.Ingredient("dirt", 1)), 40);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of("big"), List.of(tank(true, "test:water", 40))));
        host.inputs.add("dirt");

        run(5_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void pipesJudgeARecipeByTheTanksAsTheyAre() {
        addWasher(1_000, 20);
        addWashing("technicalcore", "technicalcore:wash", List.of(new RecipeType.Ingredient("dirt", 1)), 0);
        MachineType washer = lists.machines().find(WASHER).orElseThrow();
        Host host = new Host();

        assertThat(ListedRecipes.candidates(
                        lists,
                        washer,
                        (what, stack) -> true,
                        host,
                        new BlockHost.Tanks(100, Set.of()),
                        results -> true))
                .isEmpty();
        assertThat(ListedRecipes.candidates(
                        lists,
                        washer,
                        (what, stack) -> true,
                        host,
                        new BlockHost.Tanks(200, Set.of()),
                        results -> true))
                .hasSize(1);
        var kept = new PipeRecipes.Kept<String>();
        var one = new PipeRecipes.Candidate<String>("recipes", "test:one", List::of);
        assertThat(kept.get(lists, WASHER, 100, List::of)).isEmpty();
        assertThat(kept.get(lists, WASHER, 200, () -> List.of(one))).hasSize(1);
        lists.upgrades().add("test", "test:other", 0, () -> UpgradeType.of("other"));
        assertThat(kept.get(lists, WASHER, 200, List::of)).isEmpty();
    }

    @Test
    void aMachineWithSomethingElseToRunDoesNotSayThatATankIsTooSmall() {
        addWasher(20, 100);
        var dirt = List.of(new RecipeType.Ingredient("dirt", 1));
        addWashing("technicalcore", "technicalcore:a", dirt, 40);
        addWashing("technicalcore", "technicalcore:b", dirt, 10);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(tank(true, "test:water", 20))));
        host.full = true;
        host.inputs.add("dirt");

        run(1_000);

        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isNotEqualTo("technicalcore.machine.tankTooSmall");
    }

    @Test
    void aTankIsNotCalledTooSmallForALiquidThatIsNotThere() {
        addWasher(1_000, 20);
        addWashing("technicalcore", "technicalcore:wash", List.of(new RecipeType.Ingredient("dirt", 1)), 40);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of()));
        host.inputs.add("dirt");

        run(1_000);

        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isNotEqualTo("technicalcore.machine.tankTooSmall");
    }

    @Test
    void aPipeIsToldHowLargeTheTanksOfAMachineAreNow() {
        addBiggerTanks();
        addLate();
        addWasher(1_000, 20);
        load(0, BlockKind.MACHINE, WASHER, washer(List.of("big"), List.of()));
        Host pipe = load(1, BlockKind.PIPE, "late:pipe", null);
        pipe.own.put(Face.values()[0], at(0));

        blocks.mayTouch(at(1), Face.values()[0], FaceMode.PULL);

        assertThat(pipe.tanks.percent()).isEqualTo(200);
    }

    private static final String GASES = "technicalcore:gases";

    private Host block(int x, String content, long amount) {
        return load(
                x,
                BlockKind.TANK,
                "late:tank",
                TankData.FORMAT.write(new MachineBlock<>(
                        "late:tank",
                        Access.NOBODY,
                        content == null
                                ? TankData.EMPTY
                                : new TankData(content, amount, content.equals("test:water") ? 10 : 0))));
    }

    /** A pipe that pulls from the block at {@code from} and pushes into the one at {@code into}. */
    private Host pipe(int x, int from, int into) {
        return pipe(x, from, into, 1_000);
    }

    private Host pipe(int x, int from, int into, int perSecond) {
        lists.pipes()
                .add(
                        "late",
                        "late:pipe" + x,
                        0,
                        () -> PipeType.carrying(LIQUIDS, perSecond).and(GASES, perSecond));
        Host pipe = load(
                x,
                BlockKind.PIPE,
                "late:pipe" + x,
                PipeSave.FORMAT.write(new MachineBlock<>(
                        "late:pipe" + x,
                        Access.NOBODY,
                        PipeSave.NEW
                                .with(Face.EAST, PipeFace.of(FaceMode.PULL, Filter.NONE))
                                .with(Face.WEST, PipeFace.of(FaceMode.PUSH, Filter.NONE)))));
        pipe.own.put(Face.EAST, at(from));
        pipe.own.put(Face.WEST, at(into));
        return pipe;
    }

    private long amount(int x) {
        return blocks.readout(at(x)).orElseThrow().contents().amount();
    }

    private static List<?> tanksOf(Host host) {
        return (List<?>) host.saved.values().get("Tanks");
    }

    private Host washer(long in, long out, List<Map<String, Object>> tanks) {
        addLate();
        addWasher(in, out);
        // 40 water are worth 400, which with the 500 of the job pays for the 600 of the mud. Worthless water does not.
        lists.contentEnergies().add("test", "test:water", 0, () -> ContentEnergy.of(10));
        lists.contentEnergies().add("test", "test:mud", 0, () -> ContentEnergy.of(20));
        addWashing("technicalcore", "technicalcore:wash", List.of(new RecipeType.Ingredient("dirt", 1)), 40);
        return load(0, BlockKind.MACHINE, WASHER, washer(List.of(), tanks));
    }

    @Test
    void aPipeFillsAnInputTankAsFarAsItGoesAndTheRestStays() {
        Host host = washer(300, 100, List.of());
        block(2, "test:water", 500);
        pipe(1, 2, 0);

        run(6_000);

        assertThat(tanksOf(host)).isEqualTo(List.of(tank(true, "test:water", 300)));
        assertThat(amount(2)).isEqualTo(200);
    }

    @Test
    void aPipeFillsATankOnlyThroughASideThatLetsLiquidIn() {
        Host host = washer(300, 100, List.of());
        block(2, "test:water", 500);
        pipe(1, 2, 0);
        blocks.setSide(at(0), Face.EAST, LIQUIDS, SideMode.OUT);

        run(6_000);
        assertThat(amount(2)).isEqualTo(500);

        blocks.setSide(at(0), Face.EAST, LIQUIDS, SideMode.IN);
        run(6_000);
        assertThat(tanksOf(host)).isEqualTo(List.of(tank(true, "test:water", 300)));
    }

    @Test
    void aPipeEmptiesATankOnlyThroughASideThatLetsLiquidOut() {
        washer(300, 100, List.of(tank(false, "test:mud", 60)));
        block(2, null, 0);
        pipe(1, 0, 2);
        blocks.setSide(at(0), Face.WEST, LIQUIDS, SideMode.IN);

        run(6_000);
        assertThat(amount(2)).isZero();

        blocks.setSide(at(0), Face.WEST, LIQUIDS, SideMode.OUT);
        run(6_000);
        assertThat(amount(2)).isEqualTo(60);
    }

    @Test
    void aPipeEmptiesAGasTankOnlyThroughASideThatLetsGasOut() {
        lists.tanks().add("late", "late:gastank", 0, () -> TankType.of(GASES, 16_000));
        lists.machines()
                .add(
                        "late",
                        "late:boiler",
                        0,
                        () -> MachineType.of("Furnace", List.of(MachineType.Tier.of(1_000, 500, Map.of())), 0)
                                .tanks(List.of(new MachineType.TankSlot(false, GASES, 100))));
        Map<String, Object> values = new HashMap<>(furnaceWith(0, List.of()).values());
        values.put("Type", "late:boiler");
        values.put(
                "Tanks",
                List.of(Map.of("Input", false, "Index", 0, "Kind", GASES, "Content", "test:steam", "Amount", 60L)));
        load(0, BlockKind.MACHINE, "late:boiler", new SavedData(7, values));
        load(
                2,
                BlockKind.TANK,
                "late:gastank",
                TankData.FORMAT.write(new MachineBlock<>("late:gastank", Access.NOBODY, TankData.EMPTY)));
        pipe(1, 0, 2);
        blocks.setSide(at(0), Face.WEST, GASES, SideMode.IN);

        run(6_000);
        assertThat(amount(2)).isZero();

        blocks.setSide(at(0), Face.WEST, GASES, SideMode.OUT);
        run(6_000);
        assertThat(amount(2)).isEqualTo(60);
    }

    @Test
    void aPipeBringsNoLiquidThatNoRecipeOfTheMachineUses() {
        washer(300, 100, List.of());
        block(2, "test:lava", 500);
        pipe(1, 2, 0);

        run(6_000);

        assertThat(amount(2)).isEqualTo(500);
    }

    @ParameterizedTest
    @CsvSource({
        // Held amount, offered worth, what goes in.
        "0, 0, 0",
        "0, 10, 260",
        "40, 0, 0",
        "40, 10, 260"
    })
    void aPipeBringsNoLiquidThatWouldLeaveEveryRecipeRefused(long held, long worth, long goesIn) {
        Map<String, Object> good = new HashMap<>(tank(true, "test:water", held));
        good.put("Worth", 10L);
        washer(300, 100, held == 0 ? List.of() : List.of(good));
        water(2, 260, worth);
        pipe(1, 2, 0);

        run(6_000);

        assertThat(amount(2)).isEqualTo(260 - goesIn);
    }

    @ParameterizedTest
    @CsvSource({"0, 500", "10, 460"})
    void theOtherLiquidOfARecipeCountsWithTheWorthItHasInItsTank(long oil, long left) {
        addLate();
        lists.machines()
                .add(
                        "late",
                        WASHER,
                        0,
                        () -> furnace(500)
                                .tanks(List.of(
                                        new MachineType.TankSlot(true, LIQUIDS, 40),
                                        new MachineType.TankSlot(true, LIQUIDS, 40),
                                        new MachineType.TankSlot(false, LIQUIDS, 100))));
        for (String liquid : List.of("test:water", "test:oil", "test:mud")) {
            lists.contentEnergies().add("test", liquid, 0, () -> ContentEnergy.of(liquid.equals("test:mud") ? 20 : 10));
        }
        lists.recipes()
                .add(
                        "technicalcore",
                        "technicalcore:wash",
                        0,
                        () -> new RecipeType(
                                "Furnace",
                                500,
                                List.of(),
                                List.of(),
                                List.of(
                                        new ContentAmount(LIQUIDS, "test:water", 40),
                                        new ContentAmount(LIQUIDS, "test:oil", 40)),
                                List.of(new ContentAmount(LIQUIDS, "test:mud", 60))));
        Map<String, Object> held = new HashMap<>(tank(true, "test:oil", 40));
        held.put("Worth", oil);
        load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(held)));
        block(2, "test:water", 500);
        pipe(1, 2, 0);

        // Long enough for the pipe, too short for a job to empty the tanks again.
        run(1_000);

        assertThat(amount(2)).isEqualTo(left);
    }

    private Host pipe;

    /** A washer that takes dirt and water into a plate, with a pipe beside it. */
    private Host plates() {
        Host host = washer(1_000, 1_000, List.of());
        lists.recipes()
                .add(
                        "technicalcore",
                        "technicalcore:plate",
                        0,
                        () -> new RecipeType(
                                "Furnace",
                                500,
                                List.of(new RecipeType.Ingredient("dirt", 1)),
                                List.of(new RecipeType.Result(ItemMatch.material("iron", "plate"), 1, 1_000)),
                                List.of(new ContentAmount(LIQUIDS, "test:water", 40)),
                                List.of()));
        host.preferred.put("iron plate", "test:plate");
        pipe = load(1, BlockKind.PIPE, "late:pipe", null);
        pipe.own.put(Face.EAST, at(0));
        blocks.setPipeFace(at(1), Face.EAST, PipeFace.of(FaceMode.PUSH, Filter.NONE));
        return host;
    }

    private net.ofatech.technicalcore.domain.liquid.Sink tankSide() {
        blocks.mayTouch(at(1), Face.EAST, FaceMode.PUSH);
        return (net.ofatech.technicalcore.domain.liquid.Sink) blocks.beside(at(1), Face.EAST, LIQUIDS);
    }

    private Set<String> refusedToPipes() {
        blocks.mayTouch(at(1), Face.EAST, FaceMode.PUSH);
        return pipe.tanks.refused();
    }

    @Test
    void whatPipesAreToldIsAskedOnceInATickAndAgainInTheNext() {
        // A step too short for a joule leaves the machine as it is, so only the new tick can tell.
        Host host = plates();
        host.lookups = 0;

        Set<String> first = refusedToPipes();

        assertThat(refusedToPipes()).isEqualTo(first);
        assertThat(host.lookups).isEqualTo(1);
        blocks.step(1);
        refusedToPipes();
        assertThat(host.lookups).isEqualTo(2);
    }

    @Test
    void whetherALiquidMayGoInIsAskedOnceInATickAndAgainInTheNext() {
        Host host = plates();
        var side = tankSide();
        host.lookups = 0;

        // A full tank takes nothing, so nothing changes between the questions.
        side.receive("test:water", 1_000, 10);
        blocks.step(50);
        host.lookups = 0;
        assertThat(side.receive("test:water", 10, 10)).isZero();
        assertThat(side.receive("test:water", 10, 10)).isZero();
        assertThat(host.lookups).isEqualTo(1);
        blocks.step(50);
        side.receive("test:water", 10, 10);
        assertThat(host.lookups).isGreaterThan(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"upgrade", "tier", "list"})
    void aChangeOfTheMachineOrTheListsWithinATickIsAnsweredAnew(String change) {
        lists.upgrades().add("test", "test:big", 0, () -> UpgradeType.of("big").change(UpgradeType.CAPACITY, 100));
        Host host = plates();
        host.lookups = 0;
        refusedToPipes();

        switch (change) {
            case "upgrade" ->
                assertThat(blocks.addUpgrade(at(0), "big", pocket()).isSuccess())
                        .isTrue();
            case "tier" ->
                assertThat(blocks.raiseTier(at(0), 1, pocket()).isSuccess()).isTrue();
            default -> lists.upgrades().add("test", "test:other", 0, () -> UpgradeType.of("other"));
        }
        refusedToPipes();

        assertThat(host.lookups).isEqualTo(2);
    }

    @Test
    void aChangeOfTheTanksWithinATickIsAnsweredAnew() {
        plates();
        assertThat(refusedToPipes()).contains("technicalcore:plate");

        assertThat(tankSide().receive("test:water", 40, 10)).isEqualTo(40);

        assertThat(refusedToPipes()).doesNotContain("technicalcore:plate");
    }

    @Test
    void theSameLiquidAtAnotherWorthIsAnsweredAnew() {
        washer(1_000, 1_000, List.of());
        pipe = load(1, BlockKind.PIPE, "late:pipe", null);
        pipe.own.put(Face.EAST, at(0));
        blocks.setPipeFace(at(1), Face.EAST, PipeFace.of(FaceMode.PUSH, Filter.NONE));
        var side = tankSide();

        assertThat(side.receive("test:water", 40, 0)).isZero();
        assertThat(side.receive("test:water", 40, 10)).isEqualTo(40);
    }

    @ParameterizedTest
    @CsvSource({"-5, 0", "100000, 500"})
    void aForeignSinkCountsOnlyUpToWhatItWasOffered(long reported, long gone) {
        addLate();
        block(2, "test:water", 500);
        Host host = pipe(1, 2, 0);
        host.own.remove(Face.WEST);
        host.beside.put(Face.WEST, new Foreign(reported));

        run(6_000);

        assertThat(amount(2)).isEqualTo(500 - gone);
        assertThat(log.lines).filteredOn(line -> line.contains("another mod")).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({"cargo, false", "identity, false", "receive, false", "receive, true"})
    void aForeignTargetThatThrowsDropsOutAlone(String method, boolean after) {
        addLate();
        block(2, "test:water", 5_000);
        block(3, null, 0);
        Host host = pipe(1, 2, 0);
        host.own.remove(Face.WEST);
        Foreign foreign = new Foreign(0);
        foreign.breaks = method;
        foreign.after = after;
        host.beside.put(Face.WEST, foreign);
        host.own.put(Face.NORTH, at(3));
        blocks.setPipeFace(at(1), Face.NORTH, PipeFace.of(FaceMode.PUSH, Filter.NONE));

        run(30_000);

        assertThat(blocks.problems()).isEmpty();
        // What a tank was offered when it threw may be in it, so it never goes back to the source.
        assertThat(amount(2) + amount(3)).isEqualTo(5_000 - foreign.offered);
        assertThat(amount(3)).isPositive();
        // Waiting 1, 2, 4 and then 8 seconds.
        assertThat(foreign.calls).isBetween(1, 8);
        assertThat(log.lines).filteredOn(line -> line.contains("another mod")).isNotEmpty();
    }

    @Test
    void aTargetThatKeepsThrowingIsTriedLessAndLessOften() {
        addLate();
        block(2, "test:water", 100_000);
        Host host = pipe(1, 2, 0);
        host.own.remove(Face.WEST);
        Foreign foreign = new Foreign(0);
        foreign.breaks = "receive";
        host.beside.put(Face.WEST, foreign);

        List<Integer> tries = new ArrayList<>();
        for (int millis = 0; millis < 60_000 && tries.size() < 6; millis += 250) {
            int before = foreign.calls;
            run(250);
            if (foreign.calls > before) {
                tries.add(millis);
            }
        }

        assertThat(tries).hasSize(6);
        assertThat(IntStream.range(1, 6).map(i -> tries.get(i) - tries.get(i - 1)))
                .containsExactly(1_000, 2_000, 4_000, 8_000, 8_000);
    }

    @ParameterizedTest
    @CsvSource({"cargo, false", "identity, false", "slots, false", "offered, false", "move, false", "move, true"})
    void aForeignSourceThatThrowsDropsOutAlone(String method, boolean after) {
        addLate();
        block(0, null, 0);
        block(3, "test:water", 500);
        Host host = pipe(1, 2, 0);
        host.own.remove(Face.EAST);
        Foreign foreign = new Foreign(0);
        foreign.breaks = method;
        foreign.after = after;
        host.beside.put(Face.EAST, foreign);
        host.own.put(Face.NORTH, at(3));
        blocks.setPipeFace(at(1), Face.NORTH, PipeFace.of(FaceMode.PULL, Filter.NONE));

        run(30_000);

        assertThat(blocks.problems()).isEmpty();
        // What had arrived stays where it is.
        assertThat(amount(0)).isEqualTo(500 + foreign.took);
        assertThat(amount(3)).isZero();
        assertThat(log.lines).filteredOn(line -> line.contains("another mod")).hasSize(1);
    }

    @Test
    void aForeignTargetThatThrowsWhenAskedIsLeftOutAndNothingLeaves() {
        // Only a machine's tank asks before it gives.
        Host machine = washer(300, 100, List.of(tank(false, "test:mud", 60)));
        Host host = pipe(1, 0, 2);
        host.own.remove(Face.WEST);
        Foreign foreign = new Foreign(0);
        foreign.breaks = "wouldTake";
        host.beside.put(Face.WEST, foreign);

        run(30_000);

        assertThat(blocks.problems()).isEmpty();
        // Nothing was written, so the output tank still holds everything.
        assertThat(machine.saved).isNull();
        assertThat(foreign.calls).isBetween(1, 8);
        assertThat(log.lines).filteredOn(line -> line.contains("another mod")).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({"wouldTake", "cargo", "identity"})
    void aForeignTargetThatKeepsThrowingRestsAlsoWhenThePipeHasAnotherOne(String method) {
        addLate();
        lists.tanks().add("late", "late:big", 0, () -> TankType.of(LIQUIDS, 100_000));
        Host machine = washer(300, 100, List.of(tank(false, "test:mud", 1_000)));
        load(3, BlockKind.TANK, "late:tank", null);
        Host host = pipe(1, 0, 2, 10);
        host.own.remove(Face.WEST);
        Foreign foreign = new Foreign(0);
        foreign.breaks = method;
        host.beside.put(Face.WEST, foreign);
        host.own.put(Face.NORTH, at(3));
        blocks.setPipeFace(at(1), Face.NORTH, PipeFace.of(FaceMode.PUSH, Filter.NONE));

        run(30_000);

        assertThat(blocks.problems()).isEmpty();
        assertThat(amount(3)).isPositive();
        // Waiting 1, 2, 4 and then 8 seconds.
        assertThat(foreign.calls).isBetween(1, 8);
    }

    @ParameterizedTest
    @CsvSource({"slots", "offered", "move"})
    void aForeignSourceThatKeepsThrowingRests(String method) {
        addLate();
        block(2, null, 0);
        Host host = pipe(1, 0, 2);
        host.own.remove(Face.EAST);
        Foreign foreign = new Foreign(0);
        foreign.breaks = method;
        host.beside.put(Face.EAST, foreign);

        run(30_000);

        assertThat(blocks.problems()).isEmpty();
        assertThat(foreign.calls).isBetween(1, 8);
    }

    @Test
    void theWaitOfATankThatIsGoneIsForgotten() {
        addLate();
        block(2, "test:water", 100_000);
        Host host = pipe(1, 2, 0);
        host.own.remove(Face.WEST);
        Foreign foreign = new Foreign(0);
        foreign.breaks = "receive";
        host.beside.put(Face.WEST, foreign);
        run(30_000);
        host.beside.remove(Face.WEST);
        run(120_000);

        Foreign next = new Foreign(0);
        next.breaks = "receive";
        host.beside.put(Face.WEST, next);
        run(5_000);

        assertThat(next.calls).isGreaterThanOrEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource({"move, EAST", "wouldTake, WEST"})
    void aForeignContainerThatMakesOurCodeThrowOnlyDropsOut(String method, Face side) {
        addLate();
        if (side == Face.EAST) {
            block(2, null, 0);
        } else {
            washer(300, 100, List.of(tank(false, "test:mud", 1_000)));
        }
        Host host = side == Face.EAST ? pipe(1, 0, 2) : pipe(1, 0, 2, 10);
        host.own.remove(side);
        Foreign foreign = new Foreign(0);
        foreign.breaks = method;
        foreign.throwing = () -> new RecipeType.Result(ItemMatch.item("test:mud"), -1, 1_000);
        host.beside.put(side, foreign);

        run(30_000);

        assertThat(blocks.problems()).isEmpty();
        assertThat(foreign.calls).isBetween(1, 8);
    }

    @Test
    void aThrowFromAClassTheForeignContainerInheritsFromOnlyDropsItOut() {
        addLate();
        block(2, null, 0);
        Host host = pipe(1, 0, 2);
        host.own.remove(Face.EAST);
        host.beside.put(Face.EAST, new Foreign.Child());

        run(30_000);

        assertThat(blocks.problems()).isEmpty();
    }

    @Test
    void aFaultOfOurOwnStopsTheLineAlsoBesideAHealthyForeignContainer() {
        addLate();
        Host host = pipe(1, 0, 2);
        host.own.remove(Face.EAST);
        host.own.remove(Face.WEST);
        // Stands for a container of ours that the grid does not know as a block, such as our view of a chest.
        host.beside.put(Face.EAST, new OurFault());
        host.beside.put(Face.WEST, new Foreign(100));

        run(30_000);

        assertThat(blocks.problems()).isNotEmpty();
    }

    private static final class OurFault implements Container {
        @Override
        public Object identity() {
            return this;
        }

        @Override
        public String cargo() {
            return LIQUIDS;
        }

        @Override
        public int slots() {
            return 1;
        }

        @Override
        public String offered(int slot) {
            return "test:water";
        }

        @Override
        public long move(int slot, long most, Container into) {
            throw new IllegalStateException("test");
        }
    }

    private Host water(int x, long amount, long worth) {
        return load(
                x,
                BlockKind.TANK,
                "late:tank",
                TankData.FORMAT.write(
                        new MachineBlock<>("late:tank", Access.NOBODY, new TankData("test:water", amount, worth))));
    }

    @Test
    void aGasNeverEntersALiquidTank() {
        washer(300, 100, List.of());
        lists.tanks().add("late", "late:gastank", 0, () -> TankType.of(GASES, 16_000));
        load(
                2,
                BlockKind.TANK,
                "late:gastank",
                TankData.FORMAT.write(
                        new MachineBlock<>("late:gastank", Access.NOBODY, new TankData("test:water", 500))));
        pipe(1, 2, 0);

        run(6_000);

        assertThat(amount(2)).isEqualTo(500);
    }

    @Test
    void aLiquidGoesIntoOneTankAndNeverTakesTheRoomOfTheOtherOneItsRecipeNeeds() {
        addLate();
        lists.machines()
                .add(
                        "late",
                        WASHER,
                        0,
                        () -> furnace(500)
                                .tanks(List.of(
                                        new MachineType.TankSlot(true, LIQUIDS, 100),
                                        new MachineType.TankSlot(true, LIQUIDS, 100))));
        var dirt = List.of(new RecipeType.Ingredient("dirt", 1));
        for (String[] pair : new String[][] {{"water", "acid"}, {"lava", "oil"}}) {
            lists.recipes()
                    .add(
                            "technicalcore",
                            "technicalcore:" + pair[0],
                            0,
                            () -> new RecipeType(
                                    "Furnace",
                                    500,
                                    dirt,
                                    List.of(new RecipeType.Result("bar", 1, 1_000)),
                                    List.of(
                                            new ContentAmount(LIQUIDS, "test:" + pair[0], 40),
                                            new ContentAmount(LIQUIDS, "test:" + pair[1], 40)),
                                    List.of()));
        }
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of()));
        block(2, "test:water", 500);
        pipe(1, 2, 0);
        run(6_000);
        block(4, "test:lava", 500);
        pipe(3, 4, 0);
        run(6_000);
        block(6, "test:acid", 500);
        pipe(5, 6, 0);

        run(6_000);

        assertThat(tanksOf(host))
                .isEqualTo(List.of(
                        tank(true, "test:water", 100),
                        Map.of("Input", true, "Index", 1, "Kind", LIQUIDS, "Content", "test:acid", "Amount", 100L)));
        assertThat(amount(4)).isEqualTo(500);
    }

    @Test
    void aPipeToppingUpAddsNothingThatNoRecipeUses() {
        washer(4_000, 100, List.of(tank(true, "test:lava", 10)));
        block(2, "test:lava", 500);
        pipe(1, 2, 0);

        run(6_000);

        assertThat(amount(2)).isEqualTo(500);
    }

    @Test
    void aPipeGoesOnFillingTheTankThatHasTheLiquid() {
        Host host = washer(4_000, 100, List.of());
        block(2, "test:water", 3_000);
        pipe(1, 2, 0);

        run(12_000);

        assertThat(tanksOf(host)).isEqualTo(List.of(tank(true, "test:water", 3_000)));
    }

    @Test
    void aLiquidPipeTakesNothingOutOfAGasTank() {
        addLate();
        lists.machines()
                .add(
                        "late",
                        WASHER,
                        0,
                        () -> furnace(500)
                                .tanks(List.of(
                                        new MachineType.TankSlot(false, GASES, 100),
                                        new MachineType.TankSlot(false, LIQUIDS, 100))));
        Map<String, Object> steam =
                Map.of("Input", false, "Index", 0, "Kind", GASES, "Content", "test:steam", "Amount", 50L);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(steam)));
        block(2, null, 0);
        pipe(1, 0, 2);

        run(6_000);

        assertThat(amount(2)).isZero();
    }

    @Test
    void aPipeBringsNoLiquidForARecipeTheMachineRefuses() {
        washer(300, 100, List.of());
        lists.contentEnergies().add("test", "test:mud", 0, () -> ContentEnergy.of(1_000));
        block(2, "test:water", 500);
        pipe(1, 2, 0);

        run(6_000);

        assertThat(amount(2)).isEqualTo(500);
    }

    @Test
    void aPipeNeverPutsALiquidIntoATankTooSmallForTheJob() {
        addLate();
        lists.machines()
                .add(
                        "late",
                        WASHER,
                        0,
                        () -> furnace(500)
                                .tanks(List.of(
                                        new MachineType.TankSlot(true, LIQUIDS, 20),
                                        new MachineType.TankSlot(true, LIQUIDS, 100))));
        lists.recipes()
                .add(
                        "technicalcore",
                        "technicalcore:wash",
                        0,
                        () -> new RecipeType(
                                "Furnace",
                                500,
                                List.of(new RecipeType.Ingredient("dirt", 1)),
                                List.of(new RecipeType.Result("bar", 1, 1_000)),
                                List.of(
                                        new ContentAmount(LIQUIDS, "test:water", 40),
                                        new ContentAmount(LIQUIDS, "test:acid", 10)),
                                List.of()));
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of()));
        block(2, "test:water", 500);
        pipe(1, 2, 0);

        run(6_000);

        assertThat(tanksOf(host))
                .isEqualTo(List.of(Map.of(
                        "Input",
                        true,
                        "Index",
                        1,
                        "Kind",
                        LIQUIDS,
                        "Content",
                        "test:water",
                        "Amount",
                        100L,
                        "Worth",
                        10L)));
    }

    @Test
    void theRecipeThatStartsInsteadMustHaveRoomToo() {
        addPressing("test:big", "dirt", 3, 3);
        addPressing("test:mid", "clay", 2, 2);
        addPressing("test:small", "sand", 1, 1);
        Host host = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        host.room = 1;
        host.inputs.addAll(List.of("dirt", "dirt", "dirt", "clay", "clay", "sand"));

        run(10_000);

        assertThat(host.inputs).containsExactly("dirt", "dirt", "dirt", "clay", "clay");
    }

    private static long amountOf(SavedData tank) {
        return tank.values().get("Amount") instanceof Number amount ? amount.longValue() : 0;
    }

    private static long inTanks(SavedData machine) {
        return ((List<?>) machine.values().get("Tanks"))
                .stream()
                        .mapToLong(tank -> ((Number) ((Map<?, ?>) tank).get("Amount")).longValue())
                        .sum();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void unloadingEitherEndDuringATransferLosesAndDoublesNothing(int gone) {
        washer(4_000, 100, List.of());
        block(2, "test:water", 4_000);
        pipe(1, 2, 0);
        run(1_500);
        assertThat(amount(2)).isPositive().isLessThan(4_000);

        SavedData kept = blocks.unload(at(gone));
        run(3_000);
        if (gone == 0) {
            load(0, BlockKind.MACHINE, WASHER, kept);
        } else {
            load(2, BlockKind.TANK, "late:tank", kept);
        }
        run(1_000);

        assertThat(inTanks(blocks.unload(at(0))) + amountOf(blocks.unload(at(2))))
                .isEqualTo(4_000);
    }

    @Test
    void breakingTheTankDuringATransferKeepsTheRestInItsItem() {
        washer(4_000, 100, List.of());
        block(2, "test:water", 3_000);
        pipe(1, 2, 0);
        run(1_500);

        long inItem = amountOf(blocks.remove(at(2)).orElseThrow().item().orElseThrow());
        run(3_000);

        assertThat(inItem).isPositive().isLessThan(3_000);
        assertThat(inItem + inTanks(blocks.unload(at(0)))).isEqualTo(3_000);
    }

    @Test
    void breakingTheMachineDuringATransferLeavesTheRestInTheTank() {
        washer(4_000, 100, List.of());
        block(2, "test:water", 3_000);
        pipe(1, 2, 0);
        run(1_500);
        long left = amount(2);

        blocks.remove(at(0));
        run(3_000);

        assertThat(left).isPositive().isLessThan(3_000);
        assertThat(amount(2)).isEqualTo(left);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void anEndThatCannotBeSavedForAWhileIsSavedLater(int failing) {
        Host machine = washer(4_000, 100, List.of());
        Host source = block(2, "test:water", 3_000);
        pipe(1, 2, 0);
        Host broken = failing == 0 ? machine : source;
        broken.unsavable = true;
        run(8_000);

        broken.unsavable = false;
        blocks.saveAll();

        assertThat(inTanks(machine.saved)).isEqualTo(3_000);
        assertThat(amountOf(source.saved)).isZero();
    }

    private static TankLine line(boolean input, String content, long amount, long capacity) {
        return new TankLine(input, new Contents(LIQUIDS, content, amount, capacity, "", 1));
    }

    private List<TankLine> linesOf(int x) {
        return blocks.readout(at(x)).orElseThrow().tanks();
    }

    @Test
    void aMachineShowsItsTanksInputsFirstAlsoTheEmptyOnes() {
        washer(300, 100, List.of(tank(false, "test:mud", 30)));

        assertThat(linesOf(0)).containsExactly(line(true, null, 0, 300), line(false, "test:mud", 30, 100));
    }

    @Test
    void theSizeShownCountsTheUpgradesInside() {
        addLate();
        addWasher(300, 100);
        lists.upgrades().add("test", "test:big", 0, () -> UpgradeType.of("big").change(UpgradeType.CAPACITY, 100));
        load(0, BlockKind.MACHINE, WASHER, washer(List.of("big"), List.of()));

        assertThat(linesOf(0)).extracting(line -> line.contents().capacity()).containsExactly(600L, 200L);
    }

    @Test
    void aMachineWithoutItsEntryStillShowsWhatItsTanksHold() {
        load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(tank(false, "test:mud", 30))));

        assertThat(linesOf(0)).extracting(line -> line.contents().content()).containsExactly("test:mud");
        assertThat(linesOf(0)).extracting(line -> line.contents().capacity()).containsExactly(0L);
    }

    @Test
    void lookingAtTheTanksChangesNothing() {
        Host host = washer(300, 100, List.of(tank(false, "test:mud", 30)));
        blocks.saveAll();
        int saves = host.saves;

        linesOf(0);
        blocks.saveAll();

        assertThat(host.saves).isEqualTo(saves);
    }

    @Test
    void aPipeTakesOnlyWhatTheMachineMade() {
        Host host = washer(300, 100, List.of(tank(true, "test:water", 80), tank(false, "test:mud", 30)));
        block(2, null, 0);
        pipe(1, 0, 2);

        run(6_000);

        assertThat(tanksOf(host)).isEqualTo(List.of(tank(true, "test:water", 80)));
        assertThat(amount(2)).isEqualTo(30);
    }

    @Test
    void takingAnUpgradeOutOfAFullBigTankLosesNothing() {
        addBiggerTanks();
        addLate();
        addWasher(1_000, 100);
        addWashing("technicalcore", "technicalcore:wash", List.of(new RecipeType.Ingredient("dirt", 1)), 40);
        Host host =
                load(0, BlockKind.MACHINE, WASHER, washer(List.of("big"), List.of(tank(true, "test:water", 1_800))));
        block(2, "test:water", 500);
        pipe(1, 2, 0);
        blocks.removeUpgrade(at(0), 0, pocket());

        run(6_000);

        assertThat(tanksOf(host)).isEqualTo(List.of(tank(true, "test:water", 1_800)));
        assertThat(amount(2)).isEqualTo(500);
    }

    @ParameterizedTest
    @CsvSource({"39, false", "40, true"})
    void aPipeHearsOfALiquidRecipeOnlyWhileTheLiquidForOneJobIsThere(long water, boolean ready) {
        Map<String, Object> held = new HashMap<>(tank(true, "test:water", water));
        held.put("Worth", 10L);
        washer(300, 100, List.of(held));
        Host pipe = load(1, BlockKind.PIPE, "late:pipe", null);
        pipe.own.put(Face.EAST, at(0));

        blocks.mayTouch(at(1), Face.EAST, FaceMode.PULL);

        assertThat(pipe.tanks.refused()).isEqualTo(ready ? Set.of() : Set.of("technicalcore:wash"));
    }

    private static final String MUD = "test:mud";
    private static final RecipeType.Ingredient ORE = new RecipeType.Ingredient("ore", 1);

    /** One item, once for each of {@code count}, into as many bars. */
    @Test
    void anIngredientWhosePartnerIsNotThereWaitsAndTheScreenNamesThePartner() {
        lists.recipes()
                .add(
                        "test",
                        "test:alloy",
                        0,
                        () -> new RecipeType(
                                "Furnace",
                                500,
                                List.of(new RecipeType.Ingredient("copper", 1), new RecipeType.Ingredient("tin", 2)),
                                List.of(new RecipeType.Result("bronze", 1, 1_000)),
                                List.of(),
                                List.of()));
        Host host = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(2_000, List.of()));
        host.inputs.addAll(List.of("copper", "tin"));

        run(2_000);

        assertThat(host.inputs).containsExactly("copper", "tin");
        assertThat(readout(0).reason()).isEqualTo("technicalcore.machine.missingIngredient");
        assertThat(readout(0).missing()).isEqualTo(Readout.Missing.of(ItemMatch.item("tin")));

        host.inputs.add("tin");
        run(2_000);

        assertThat(host.inputs).isEmpty();
        assertThat(readout(0).reason()).isEmpty();
        assertThat(readout(0).missing()).isNull();
    }

    @Test
    void theBenchRecipeThatLacksSomethingIsNamedToo() {
        Host host = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(2_000, List.of()));
        host.partial = new BlockHost.Partial(
                1, new Recipe.Rank(2, 2, "bench"), Readout.Missing.of(ItemMatch.resourceType("Wood_Trunk")));
        host.inputs.add("stick");

        run(2_000);

        assertThat(readout(0).missing()).isEqualTo(host.partial.missing());
    }

    private void addPressing(String id, String item, int count, int bars) {
        lists.recipes()
                .add(
                        "test",
                        id,
                        0,
                        () -> new RecipeType(
                                "Furnace",
                                500,
                                Collections.nCopies(count, new RecipeType.Ingredient(item, 1)),
                                Collections.nCopies(bars, new RecipeType.Result("bar", 1, 1_000)),
                                List.of(),
                                List.of()));
    }

    @Test
    void aRecipeWithNoRoomForItsResultsLetsOneThatTakesNothingOfItsStart() {
        addPressing("test:big", "ore", 2, 2);
        addPressing("test:small", "dirt", 1, 1);
        Host host = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        // Something lies there: two do not fit now, but would once it is taken.
        host.room = 2;
        host.outputs.add("old");
        host.inputs.addAll(List.of("ore", "ore", "dirt"));

        run(10_000);

        assertThat(host.outputs).containsExactly("old", "bar");
        assertThat(host.inputs).containsExactly("ore", "ore");
    }

    /** A furnace with a full output of two, whose best recipe makes {@code big} and the other one bar. */
    private Host waiting(int big) {
        addPressing("test:big", "ore", 2, big);
        addPressing("test:small", "dirt", 1, 1);
        Host host = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        host.room = 2;
        host.outputs.addAll(List.of("old", "old"));
        host.inputs.addAll(List.of("ore", "ore"));
        host.inputs.addAll(Collections.nCopies(50, "dirt"));
        return host;
    }

    @ParameterizedTest
    @CsvSource({"bar, bar", "bar, plate"})
    void aRecipeThatNeverFitsKeepsNoRoomForItself(String first, String second) {
        lists.recipes()
                .add(
                        "test",
                        "test:huge",
                        0,
                        () -> new RecipeType(
                                "Furnace",
                                500,
                                Collections.nCopies(2, new RecipeType.Ingredient("stone", 1)),
                                List.of(
                                        new RecipeType.Result(first, 1, 1_000),
                                        new RecipeType.Result(second, 1, 1_000)),
                                List.of(),
                                List.of()));
        addPressing("test:small", "dirt", 1, 1);
        Host host = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(2_000, List.of()));
        host.realOutputs(1);
        host.inputs.addAll(List.of("stone", "stone"));
        host.inputs.addAll(Collections.nCopies(3, "dirt"));

        for (int i = 0; i < 3; i++) {
            run(2_000);
            host.stored[0] = null;
        }

        assertThat(host.inputs).containsExactly("stone", "stone");
        run(2_000);
        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isEqualTo("technicalcore.machine.tooBig");
    }

    @Test
    void roomKeptForTheBestRecipeIsSaidOnTheScreen() {
        addPressing("test:big", "ore", 2, 2);
        addPressing("test:small", "dirt", 1, 1);
        Host host = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        host.realOutputs(2);
        host.stored[0] = "old";
        host.stored[1] = "old";
        host.inputs.addAll(List.of("ore", "ore", "dirt"));
        run(2_000);
        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isEmpty();

        host.stored[0] = null;
        run(2_000);

        assertThat(host.inputs).containsExactly("ore", "ore", "dirt");
        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isEqualTo("technicalcore.machine.roomKept");
        host.stored[1] = null;
        run(2_000);
        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isEmpty();
    }

    @Test
    void theBestRecipeStartsInTheEndWhileTheOutputKeepsBeingEmptiedOneByOne() {
        Host host = waiting(2);

        for (int i = 0; i < 10; i++) {
            run(10_000);
            if (!host.outputs.isEmpty()) {
                host.outputs.removeFirst();
            }
        }

        assertThat(host.inputs).doesNotContain("ore");
    }

    @Test
    void aRecipeThatNeverGetsRoomDoesNotStopTheOthersForGood() {
        // It fits an empty output, but the others never leave that much.
        Host host = waiting(3);
        host.room = 3;
        host.outputs.add("old");
        run(1_000);
        host.outputs.removeFirst();

        run(50_000);
        assertThat(host.outputs).containsExactly("old", "old");

        run(20_000);
        assertThat(host.outputs).containsExactly("old", "old", "bar");
    }

    @Test
    void theRoomThatOpensInAnOutputTankIsKeptForTheBestRecipeToo() {
        addLate();
        addWasher(1_000, 60);
        lists.recipes()
                .add("technicalcore", "technicalcore:big", 0, () -> washingType(Collections.nCopies(2, ORE), 0, 60));
        lists.recipes()
                .add(
                        "technicalcore",
                        "technicalcore:small",
                        0,
                        () -> washingType(List.of(new RecipeType.Ingredient("dirt", 1)), 0, 30));
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(tank(false, "test:mud", 60))));
        block(2, null, 0);
        lists.pipes().add("late", "late:slow", 0, () -> PipeType.carrying(LIQUIDS, 10));
        Host pipe = load(
                1,
                BlockKind.PIPE,
                "late:slow",
                PipeSave.FORMAT.write(new MachineBlock<>(
                        "late:slow",
                        Access.NOBODY,
                        PipeSave.NEW
                                .with(Face.EAST, PipeFace.of(FaceMode.PULL, Filter.NONE))
                                .with(Face.WEST, PipeFace.of(FaceMode.PUSH, Filter.NONE)))));
        pipe.own.put(Face.EAST, at(0));
        pipe.own.put(Face.WEST, at(2));
        host.inputs.addAll(List.of("ore", "ore"));
        host.inputs.addAll(Collections.nCopies(20, "dirt"));

        run(30_000);

        assertThat(host.inputs).doesNotContain("ore");
    }

    @Test
    void aFullOutputNeverTurnsTheSameItemIntoSomethingElse() {
        addPressing("test:big", "dirt", 2, 2);
        addPressing("test:small", "dirt", 1, 1);
        Host host = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        // Something lies there: two do not fit now, but would once it is taken.
        host.room = 2;
        host.outputs.add("old");
        host.inputs.addAll(List.of("dirt", "dirt"));

        run(10_000);

        assertThat(host.inputs).containsExactly("dirt", "dirt");
        assertThat(blocks.readout(at(0)).orElseThrow().state()).isEqualTo(Readout.State.OUTPUT_FULL);
    }

    @Test
    void aFullOutputNeverTurnsTheSameLiquidIntoSomethingElse() {
        addWasher(1_000, 1_000);
        addPressing("test:unused", "stone", 1, 1);
        for (var each : List.of(Map.entry("ore", 2), Map.entry("dirt", 1))) {
            lists.recipes()
                    .add(
                            "technicalcore",
                            "technicalcore:" + each.getKey(),
                            0,
                            () -> new RecipeType(
                                    "Furnace",
                                    500,
                                    Collections.nCopies(each.getValue(), new RecipeType.Ingredient(each.getKey(), 1)),
                                    Collections.nCopies(each.getValue(), new RecipeType.Result("bar", 1, 1_000)),
                                    List.of(new ContentAmount(LIQUIDS, "test:water", 10)),
                                    List.of()));
        }
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(tank(true, "test:water", 100))));
        // Something lies there: two do not fit now, but would once it is taken.
        host.room = 2;
        host.outputs.add("old");
        host.inputs.addAll(List.of("ore", "ore", "dirt"));

        run(10_000);

        assertThat(host.inputs).containsExactly("ore", "ore", "dirt");
    }

    @Test
    void aBenchRecipeWithNoRoomLetsAListedOneStartAndTheOtherWayRound() {
        addPressing("test:big", "dirt", 2, 2);
        Host host = load(0, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        // Something lies there: two do not fit now, but would once it is taken.
        host.room = 2;
        host.outputs.add("old");
        host.inputs.addAll(List.of("dirt", "dirt", "ore"));

        run(10_000);

        assertThat(host.inputs).containsExactly("dirt", "dirt");

        addPressing("test:small", "sand", 1, 1);
        Host other = load(1, BlockKind.MACHINE, FURNACE, furnaceWith(1_000, List.of()));
        other.contents = new Recipe<>(List.of("iron"), List.of("bar", "bar"), 500, List.of(), other.benchRank);
        // Something lies there: two do not fit now, but would once it is taken.
        other.room = 2;
        other.outputs.add("old");
        other.inputs.addAll(List.of("iron", "sand"));

        run(10_000);

        assertThat(other.inputs).containsExactly("iron");
    }

    private Host pouring(List<Map<String, Object>> tanks) {
        addBiggerTanks();
        addLate();
        addWasher(1_000, 20);
        addWashing("technicalcore", "technicalcore:wash", List.of(new RecipeType.Ingredient("dirt", 1)), 0);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of("big"), tanks));
        host.inputs.add("dirt");
        run(50);
        assertThat(host.inputs).isEmpty();
        assertThat(blocks.removeUpgrade(at(0), 0, pocket()).isSuccess()).isTrue();
        return host;
    }

    @Test
    void aJobWhoseTankBecameTooSmallPoursOverItsSizeAndFinishes() {
        Host host = pouring(List.of());

        run(10_000);

        assertThat(host.outputs).containsExactly("bar");
        assertThat(tanksOf(host)).isEqualTo(List.of(tank(false, MUD, 30)));
    }

    @Test
    void aJobTooLargeForItsTankWaitsUntilTheTankIsEmpty() {
        Host host = pouring(List.of(tank(false, MUD, 5)));

        run(10_000);

        assertThat(host.outputs).isEmpty();
        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isEqualTo("technicalcore.machine.tankFull");

        block(2, null, 0);
        pipe(1, 0, 2);
        run(30_000);

        assertThat(host.outputs).containsExactly("bar");
        assertThat(amount(2)).isEqualTo(35);
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void theMachineAndItsPipesAgreeWhichRecipeMayRun(long seed) {
        Random random = new Random(seed);
        addBiggerTanks();
        addLate();
        lists.upgrades()
                .add("test", "test:saver", 0, () -> UpgradeType.of("saver").change(UpgradeType.ENERGY, -80));
        addWasher(20 + random.nextInt(60), 20 + random.nextInt(60));
        long water = random.nextInt(3) * 30;
        long mud = random.nextInt(3) * 30;
        lists.contentEnergies().add("test", "test:water", 0, () -> ContentEnergy.of(1 + random.nextInt(3)));
        lists.contentEnergies().add("test", MUD, 0, () -> ContentEnergy.of(1 + random.nextInt(30)));
        lists.recipes()
                .add(
                        "technicalcore",
                        "technicalcore:wash",
                        0,
                        () -> washingType(List.of(new RecipeType.Ingredient("dirt", 1)), water, mud));
        List<String> upgrades = List.of(List.of(), List.of("big"), List.of("saver")).get(random.nextInt(3)).stream()
                .map(String.class::cast)
                .toList();
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(upgrades, List.of(tank(true, "test:water", 200))));
        Host pipe = load(1, BlockKind.PIPE, "late:pipe", null);
        pipe.own.put(Face.EAST, at(0));
        blocks.mayTouch(at(1), Face.EAST, FaceMode.PULL);
        boolean brought = !ListedRecipes.candidates(
                        lists,
                        lists.machines().find(WASHER).orElseThrow(),
                        (what, stack) -> true,
                        host,
                        pipe.tanks,
                        results -> true)
                .isEmpty();
        host.inputs.add("dirt");

        run(50);

        assertThat(host.inputs.isEmpty()).isEqualTo(brought);
    }

    private static LongStream seeds() {
        return LongStream.range(0, 80);
    }

    @Test
    void theRawTableRefusesContentsUnderOurModIdToo() {
        clashes.<RecipeType>table("technicalcore:recipes", Text.key("test", "test"))
                .put(
                        "technicalcore",
                        "technicalcore:sneak",
                        0,
                        washingType(List.of(new RecipeType.Ingredient("dirt", 1)), 0, 30));

        assertThat(lists.runnableRecipes()).isEmpty();
    }

    @Test
    void anOldTankTooSmallGoesAlsoWithAnEmptyBuffer() {
        addBiggerTanks();
        addWasher(1_000, 20);
        addWashing("technicalcore", "technicalcore:wash", List.of(new RecipeType.Ingredient("dirt", 1)), 40);
        Map<String, Object> saved = new HashMap<>(
                washer(List.of(), List.of(tank(true, "test:water", 40))).values());
        saved.put("Energy", 0L);
        Host host = load(0, BlockKind.MACHINE, WASHER, new SavedData(3, saved));
        host.inputs.add("dirt");
        run(1_000);
        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isEqualTo("technicalcore.machine.tankTooSmall");

        assertThat(blocks.addUpgrade(at(0), "big", pocket()).isSuccess()).isTrue();
        run(1_000);

        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isNotEqualTo("technicalcore.machine.tankTooSmall");
    }

    @Test
    void aJobWaitingForAFullTankSaysSo() {
        addWasher(1_000, 30);
        Host host = load(
                0,
                BlockKind.MACHINE,
                WASHER,
                washer(List.of(), List.of(tank(true, "test:water", 80), tank(false, "test:mud", 30))));
        host.inputs.add("ore");
        host.contents = washing(host);

        run(2_000);

        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isEqualTo("technicalcore.machine.tankFull");
        assertThat(host.inputs).containsExactly("ore");
    }

    @Test
    void aFinishedJobNoTankCanHoldIsKeptSaysSoAndGoesOnWhenTheTankIsBack() {
        Map<String, Object> done = Map.of(
                "Ingredients", List.of("ore"),
                "Results", List.of("bar"),
                "Joules", 500L,
                "Paid", 500L,
                "Made", List.of(Map.of("Kind", LIQUIDS, "Content", "test:mud", "Amount", 30L)));
        Map<String, Object> values = new HashMap<>(furnaceWith(0, List.of()).values());
        values.put("Jobs", List.of(done));
        Host host = load(0, BlockKind.MACHINE, FURNACE, new SavedData(3, values));

        run(2_000);

        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isEqualTo(NO_TANK);
        assertThat(log.lines)
                .filteredOn(line -> line.contains("no output tank"))
                .hasSize(1);
        assertThat(host.outputs).isEmpty();
    }

    @Test
    void anUpgradeNeverMakesATankLargerThanSavedDataHolds() {
        addWasher(TankData.MOST, TankData.MOST);
        lists.upgrades().add("late", "late:big", 0, () -> UpgradeType.of("big").change(UpgradeType.CAPACITY, 900));
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of("big"), List.of()));

        run(1_000);

        assertThat(blocks.problems()).isEmpty();
    }

    @Test
    void aMachineWhoseEntryLostTheTankOfItsContentsStaysOffAndKeepsThem() {
        SavedData saved = washer(List.of(), List.of(tank(true, "test:water", 80)));
        lists.machines().add("late", WASHER, 0, () -> furnace(500));
        Host host = load(0, BlockKind.MACHINE, WASHER, saved);
        host.inputs.add("ore");

        run(2_000);

        assertThat(host.inputs).containsExactly("ore");
        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isEqualTo("technicalcore.machine.shapeChanged");
        assertThat(blocks.unload(at(0)).values().get("Tanks"))
                .isEqualTo(saved.values().get("Tanks"));
    }

    @Test
    void aTankOfAnotherKindThanWhatWasSavedDoesNotTakeItOver() {
        lists.machines()
                .add(
                        "late",
                        WASHER,
                        0,
                        () -> furnace(500)
                                .tanks(List.of(new MachineType.TankSlot(true, "technicalcore:gases", 1_000))));
        load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(tank(true, "test:water", 80))));

        assertThat(blocks.readout(at(0)).orElseThrow().reason()).isEqualTo("technicalcore.machine.shapeChanged");
    }

    @Test
    void aMachineSaysWhenBreakingItLosesContents() {
        addWasher(1_000, 1_000);
        load(0, BlockKind.MACHINE, WASHER, null);
        load(1, BlockKind.MACHINE, FURNACE, null);

        assertThat(blocks.readout(at(0)).orElseThrow().losesContents()).isTrue();
        assertThat(blocks.readout(at(1)).orElseThrow().losesContents()).isFalse();
    }

    /** With its entry gone, only what is saved says whether breaking it loses something. */
    @Test
    void aMachineWithoutItsEntryLosesContentsIfAJobOrATankHoldsSome() {
        Supplier<MachineType> type = () -> furnace(500)
                .tanks(List.of(
                        new MachineType.TankSlot(true, LIQUIDS, 1_000),
                        new MachineType.TankSlot(false, LIQUIDS, 1_000)));
        Subscription added = lists.machines().add("late", WASHER, 0, type);
        Host running = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(tank(true, "test:water", 40))));
        running.inputs.add("ore");
        running.contents = washing(running);
        run(100);
        Map<String, Object> onlyAJob = new HashMap<>(blocks.unload(at(0)).values());
        onlyAJob.remove("Tanks");
        added.close();

        load(1, BlockKind.MACHINE, WASHER, new SavedData(3, onlyAJob));
        load(2, BlockKind.MACHINE, WASHER, washer(List.of(), List.of()));
        run(100);

        assertThat(blocks.readout(at(1)).orElseThrow().losesContents()).isTrue();
        assertThat(blocks.readout(at(2)).orElseThrow().losesContents()).isFalse();
    }

    @Test
    void aDamagedTankSaveKeepsTheMachineOffWithItsData() {
        addWasher(1_000, 1_000);
        Map<String, Object> worth = new HashMap<>(tank(true, "test:water", 80));
        worth.put("Worth", "much");
        int x = 0;
        for (Object damaged : List.of(List.of(worth), "no list")) {
            Map<String, Object> values =
                    new HashMap<>(washer(List.of(), List.of()).values());
            values.put("Tanks", damaged);
            load(x, BlockKind.MACHINE, WASHER, new SavedData(3, values));
            run(100);

            assertThat(blocks.readout(at(x)).orElseThrow().state()).isEqualTo(Readout.State.UNREADABLE);
            assertThat(blocks.unload(at(x)).values().get("Tanks")).isEqualTo(damaged);
            x++;
        }
    }

    @Test
    void theEnergyValueOfAContentReachesTheTanksOfAMachine() {
        addWasher(1_000, 1_000);
        lists.contentEnergies().add("test", "test:water", 0, () -> ContentEnergy.of(20));
        Map<String, Object> water = new HashMap<>(tank(true, "test:water", 40));
        water.put("Worth", 20L);
        Host host = load(0, BlockKind.MACHINE, WASHER, washer(List.of(), List.of(water)));
        host.inputs.add("ore");
        // 900 joules come out. 500 from the cable alone do not pay for them, with 800 in the water they do.
        host.contents = new Recipe<>(
                List.of("ore"),
                List.of("bar"),
                500,
                List.of(),
                host.benchRank,
                List.of(new ContentAmount(LIQUIDS, "test:water", 40)),
                List.of(new net.ofatech.technicalcore.domain.liquid.MachineTanks.Output(
                        LIQUIDS, new TankData("test:mud", 30, 30))));

        run(2_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aMachineWithContentsWhoseEntryIsGoneKeepsThemUntilItIsBack() {
        Supplier<MachineType> type = () -> furnace(500).tanks(List.of(new MachineType.TankSlot(true, LIQUIDS, 1_000)));
        Subscription added = lists.machines().add("late", WASHER, 0, type);
        SavedData saved = washer(List.of(), List.of(tank(true, "test:water", 80)));
        Host host = load(0, BlockKind.MACHINE, WASHER, saved);

        added.close();
        run(100);

        Readout gone = blocks.readout(at(0)).orElseThrow();
        assertThat(gone.state()).isEqualTo(Readout.State.TYPE_MISSING);
        assertThat(gone.losesContents()).isTrue();

        lists.machines().add("late", WASHER, 0, type);
        host.inputs.add("ore");
        host.contents = new Recipe<>(
                List.of("ore"),
                List.of("bar"),
                500,
                List.of(),
                host.benchRank,
                List.of(new ContentAmount(LIQUIDS, "test:water", 80)),
                List.of());
        run(2_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    private Host load(int x, BlockKind kind, String type, SavedData saved) {
        Host host = new Host();
        blocks.load(at(x), kind, type, saved, Face.UP, host);
        return host;
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private static MachineType furnace(long watts) {
        return MachineType.of("Furnace", List.of(MachineType.Tier.of(1_000, watts, Map.of())), 1);
    }

    private record Late(BlockKind kind, String type, SavedData saved) {}

    /** One entry for every kind of block that has one, apart from machines. */
    private List<Subscription> addLate() {
        return List.of(
                lists.lines().add("late", "late:cable", 0, () -> LineType.of(PowerKind.ELECTRICITY, 1_000, 10_000)),
                lists.stores()
                        .add("late", "late:battery", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 2_000)),
                lists.sources()
                        .add(
                                "late",
                                "late:generator",
                                0,
                                () -> SourceType.of(PowerKind.ELECTRICITY, 1_000)
                                        .capacity(1_000)),
                lists.sources()
                        .add(
                                "late",
                                "late:engine",
                                0,
                                () -> SourceType.turning(1_000, 60).capacity(1_000)),
                lists.converters().add("late", "late:converter", 0, () -> ConverterType.of(1_000, 1_000, 120)),
                lists.tanks().add("late", "late:tank", 0, () -> TankType.of(ContentKind.LIQUIDS, 16_000)),
                lists.pipes()
                        .add(
                                "late",
                                "late:pipe",
                                0,
                                () -> PipeType.carrying(ContentKind.ITEMS, 8).and(ContentKind.LIQUIDS, 1_000)));
    }

    private static SavedData block(String type, Map<String, Object> values) {
        Map<String, Object> all = new HashMap<>(values);
        all.put("Type", type);
        all.put("Private", false);
        return new SavedData(1, all);
    }

    private static BlockAddress address(int x) {
        return new BlockAddress("world", at(x));
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    private static SavedData cable(long share) {
        return CableData.FORMAT.write(new CableData(share, Set.of()));
    }

    private static SavedData chargedBattery(long joules) {
        return new SavedData(3, Map.of("Type", BATTERY, "Private", false, "Energy", joules));
    }

    private static SavedData furnaceWith(long joules, List<String> upgrades) {
        return new SavedData(
                1,
                Map.of(
                        "Type",
                        FURNACE,
                        "Private",
                        false,
                        "Tier",
                        1,
                        "Upgrades",
                        upgrades,
                        "PaidForTier",
                        List.of(),
                        "Energy",
                        joules));
    }

    public static class TextItems implements ItemStacks<String> {
        boolean unwritable;

        @Override
        public String id(String stack) {
            return stack;
        }

        @Override
        public int count(String stack) {
            return 1;
        }

        @Override
        public String withCount(String stack, int count) {
            return stack;
        }

        @Override
        public int maxCount(String stack) {
            return 1;
        }

        @Override
        public boolean same(String one, String other) {
            return one.equals(other);
        }

        @Override
        public Object write(String stack) {
            if (unwritable) {
                throw new IllegalStateException("bad item");
            }
            return stack;
        }

        @Override
        public String read(Object saved) {
            return (String) saved;
        }
    }

    /** Smelts one ore into one bar in a second at 500 W. One fuel burns for four seconds. */
    public static class Host implements BlockHost<String>, Slots<String> {
        final List<String> inputs = new ArrayList<>();
        final List<String> outputs = new ArrayList<>();
        int fuel;
        int saves;
        SavedData saved;
        boolean failing;
        boolean full;
        int room = 1_000;
        /** Output slots as the game has them, one item each, instead of {@code outputs}. */
        ItemSlots<String> real;

        String[] stored;
        int addsBeforeFailing = -1;
        boolean unsavable;
        Surroundings around;
        final Map<Face, Container> beside = new EnumMap<>(Face.class);
        /** Where the containers beside it are, if they are our own blocks. */
        final Map<Face, BlockPos> own = new EnumMap<>(Face.class);
        /** Where every container is that is not ours. */
        static final BlockPos CHEST = new BlockPos(9, 9, 9);

        BlockHost.Tanks tanks;

        boolean blind;

        @Override
        public Neighbour beside(Face face, Function<BlockPos, BlockHost.Tanks> asked) {
            if (blind) {
                throw new IllegalStateException("broken chest");
            }
            if (own.containsKey(face)) {
                tanks = asked.apply(own.get(face));
            }
            Container container = beside.get(face);
            BlockPos ours = own.get(face);
            if (container == null && ours == null) {
                return null;
            }
            return new Neighbour(container, ours == null ? CHEST : ours, ours != null);
        }

        @Override
        public Surroundings around() {
            return around;
        }

        @Override
        public void save(SavedData data) {
            net.ofatech.technicalcore.infrastructure.platforms.hytale.block.HytaleSave.check(data);
            if (unsavable) {
                throw new IllegalStateException("cannot save");
            }
            saves++;
            saved = data;
        }

        @Override
        public Slots<String> slots() {
            return this;
        }

        /** How the bench's recipe ranks against the listed ones. */
        Recipe.Rank benchRank = new Recipe.Rank(1, 1, "bench");

        Recipe<String> contents;

        /** The preferred item of "material form". */
        final Map<String, String> preferred = new HashMap<>();

        int lookups;

        List<RecipeType.Ingredient> asked;

        @Override
        public Optional<String> preferred(String material, String form) {
            lookups++;
            return Optional.ofNullable(preferred.get(material + " " + form));
        }

        @Override
        public Optional<List<String>> pick(List<RecipeType.Ingredient> ingredients) {
            asked = ingredients;
            if (inputs.isEmpty()) {
                return Optional.empty();
            }
            List<String> left = new ArrayList<>(inputs);
            List<String> picked = ingredients.stream()
                    .flatMap(ingredient ->
                            java.util.Collections.nCopies(
                                    ingredient.count(), ingredient.what().name())
                                    .stream())
                    .toList();
            return picked.stream().allMatch(left::remove) ? Optional.of(picked) : Optional.empty();
        }

        @Override
        public String stack(String item, int count) {
            if ("Empty".equals(item)) {
                throw new IllegalArgumentException("itemId cannot be BlockTypeKey.EMPTY!");
            }
            return item;
        }

        int recipeAsks;

        Partial partial;

        @Override
        public Optional<Partial> partial(MachineType type) {
            return Optional.ofNullable(partial);
        }

        boolean untold;

        @Override
        public Object itemsNow() {
            if (untold) {
                return null;
            }
            return List.of(List.copyOf(inputs), List.copyOf(outputs));
        }

        @Override
        public Recipe<String> nextRecipe(MachineType type, Predicate<Recipe<String>> wanted) {
            recipeAsks++;
            if (contents != null && wanted.test(contents)) {
                return contents;
            }
            if (failing) {
                throw new IllegalStateException("broken addon");
            }
            Recipe<String> ore = new Recipe<>(List.of("ore"), List.of("bar"), 500, List.of(), benchRank);
            return inputs.contains("ore") && wanted.test(ore) ? ore : null;
        }

        @Override
        public Set<String> items() {
            return Set.copyOf(inputs);
        }

        @Override
        public List<String> inputStacks() {
            return List.copyOf(inputs);
        }

        @Override
        public boolean returnItem(String item) {
            return inputs.add(item);
        }

        @Override
        public int freeOutputs() {
            return full ? 0 : Math.max(0, room - outputs.size());
        }

        @Override
        public boolean useItem(String item) {
            return inputs.remove(item);
        }

        @Override
        public long useFuel() {
            if (fuel == 0) {
                return 0;
            }
            fuel--;
            return 4_000;
        }

        @Override
        public boolean take(List<String> ingredients) {
            List<String> left = new ArrayList<>(inputs);
            return ingredients.stream().allMatch(left::remove)
                    && ingredients.stream().allMatch(inputs::remove);
        }

        @Override
        public long stored() {
            return real != null ? real.stored() : outputs.size();
        }

        void realOutputs(int slots) {
            stored = new String[slots];
            real = new ItemSlots<>(
                    new TextItems(),
                    new ItemSlots.Store<>() {
                        @Override
                        public String get(int slot) {
                            return stored[slot];
                        }

                        @Override
                        public void set(int slot, String stack) {
                            stored[slot] = stack;
                        }
                    },
                    0,
                    slots);
        }

        @Override
        public boolean fits(List<String> results) {
            if (real != null) {
                return real.fits(results);
            }
            return !full && outputs.size() + results.size() <= room;
        }

        @Override
        public boolean couldFit(List<String> results) {
            return real != null ? real.couldFit(results) : results.size() <= room;
        }

        @Override
        public boolean add(List<String> results) {
            if (addsBeforeFailing-- == 0) {
                throw new IllegalStateException("broken slots");
            }
            if (real != null) {
                return real.add(results);
            }
            // As the real slots, never more than they have room for.
            if (!fits(results)) {
                return false;
            }
            outputs.addAll(results);
            return true;
        }
    }

    @Test
    void electricAndHeatLinesAreCutJoinedUnloadedAndRestartedWithoutLoss() {
        lists.lines().add("test", "test:warm", 0, () -> LineType.of(PowerKind.HEAT, 1_000, 10_000));
        for (String type : List.of(CABLE, "test:warm")) {
            blocks = fresh();
            SavedData first = type.equals(CABLE) ? cable(300) : heated(100_000);
            SavedData second = type.equals(CABLE) ? cable(100) : heated(100_000);
            load(0, BlockKind.LINE, type, first);
            load(1, BlockKind.LINE, type, second);
            run(50);
            long whole = blocks.readout(at(0)).orElseThrow().energy();
            // Only the air may take heat, and in these few steps less than a hundredth.
            long least = type.equals(CABLE) ? whole : whole - whole / 100;

            blocks.setFace(at(0), Face.EAST, false);
            run(50);
            long cut = blocks.readout(at(0)).orElseThrow().energy()
                    + blocks.readout(at(1)).orElseThrow().energy();
            assertThat(cut).as("%s cut", type).isBetween(least, whole);
            blocks.setFace(at(0), Face.EAST, true);
            run(50);
            assertThat(blocks.readout(at(0)).orElseThrow().energy())
                    .as("%s joined", type)
                    .isBetween(least, whole);

            // One end leaves with its share, and the other keeps only its own.
            SavedData one = blocks.unload(at(0));
            run(50);
            assertThat(blocks.readout(at(1)).orElseThrow().energy())
                    .as("%s half away", type)
                    .isBetween(least / 4, whole * 3 / 4);
            load(0, BlockKind.LINE, type, one);
            run(50);
            assertThat(blocks.readout(at(0)).orElseThrow().energy())
                    .as("%s back", type)
                    .isBetween(least, whole);

            one = blocks.unload(at(0));
            SavedData other = blocks.unload(at(1));
            blocks = fresh();
            load(0, BlockKind.LINE, type, one);
            load(1, BlockKind.LINE, type, other);
            run(50);
            assertThat(blocks.readout(at(0)).orElseThrow().energy())
                    .as("%s restarted", type)
                    .isBetween(least, whole);
            assertThat(whole).isPositive();
        }
    }

    @Test
    void aPipeAmountFillsAMachineTankUpToItAndLeavesThatMuchBehind() {
        Host host = washer(300, 100, List.of());
        Host source = block(2, "test:water", 500);
        Filter upTo = Filter.of(List.of("test:water"), false).withAmount("test:water", 120);
        Filter leave = Filter.of(List.of("test:water"), false).withAmount("test:water", 420);
        pipe(1, 2, 0);
        blocks.setPipeFace(at(1), Face.EAST, PipeFace.of(FaceMode.PULL, leave));
        blocks.setPipeFace(at(1), Face.WEST, PipeFace.of(FaceMode.PUSH, upTo));

        run(10_000);

        assertThat(tanksOf(host)).isEqualTo(List.of(tank(true, "test:water", 80)));
        assertThat(amount(2)).isEqualTo(420);

        blocks.setPipeFace(at(1), Face.EAST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        run(10_000);

        assertThat(tanksOf(host)).isEqualTo(List.of(tank(true, "test:water", 120)));
        assertThat(amount(2)).isEqualTo(380);
    }
}
