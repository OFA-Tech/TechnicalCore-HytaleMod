package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.CableData;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.ports.mods.MaterialValues;
import net.ofatech.technicalcore.domain.rotation.ConverterData;
import net.ofatech.technicalcore.domain.rotation.ConverterSave;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeSettings;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** The shares of the design, on the entries that ship and not on entries a test made up. */
@Timeout(30)
class OwnSteamChainTest {

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);

    OwnSteamChainTest() {
        new OwnBlocks(lists, new FakeSettings().api, MaterialValues.NONE).setup(null);
    }

    @Test
    void theShippedBoilerAndEnginesKeepWhatTheDesignSays() {
        assertThat(kept("boiler")).isEqualTo(864);
        assertThat(kept("steam_engine")).isEqualTo(400);
        assertThat(kept("turbine")).isEqualTo(500);
    }

    @Test
    void oneConverterOnTheTurbineTakesOnlyItsOwnForce() {
        steam("turbine");
        converter(new BlockPos(3, 1, 0), Face.DOWN, new BlockPos(3, 2, 0), new BlockPos(3, 3, 0));

        assertThat(watts()).isCloseTo(900, within(20L));
    }

    /**
     * The whole chain as it ships. The converters ask for a little less than the steam gives: one directly on the
     * turbine and one behind gears that turn a quarter as fast.
     */
    @Test
    void aFireboxGivesBetween1100And1170WattsThroughTheTurbine() {
        PlacedBlocksTest.Host firebox = new PlacedBlocksTest.Host();
        firebox.fuel = 1_000_000;
        chain("turbine", null);
        blocks.load(new BlockPos(1, 0, 1), BlockKind.SOURCE, "technicalcore:firebox", null, Face.UP, firebox);
        load(new BlockPos(3, 1, 0), BlockKind.GEARBOX, "gearbox", null, Face.UP);
        converter(new BlockPos(2, 1, 0), Face.EAST, new BlockPos(1, 1, 0), new BlockPos(0, 1, 0));
        load(new BlockPos(3, 2, 0), BlockKind.SMALL_GEAR, "small_gear", null, Face.UP);
        load(new BlockPos(4, 2, 0), BlockKind.LARGE_GEAR, "large_gear", null, Face.UP);
        load(new BlockPos(4, 3, 0), BlockKind.SMALL_GEAR, "small_gear", null, Face.UP);
        load(new BlockPos(5, 3, 0), BlockKind.LARGE_GEAR, "large_gear", null, Face.UP);
        converter(new BlockPos(5, 4, 0), Face.DOWN, new BlockPos(5, 5, 0), new BlockPos(5, 6, 0));

        assertThat(watts(300, 600)).isBetween(1_100L, 1_170L);
    }

    @Test
    void aClosedLoopOfShippedBlocksEndsWithLessThanItStartedWith() {
        chain("turbine", CableData.FORMAT.write(new CableData(900_000, java.util.Set.of(), 200)));
        load(new BlockPos(3, 1, 0), BlockKind.CONVERTER, "converter", null, Face.DOWN);
        load(new BlockPos(2, 1, 0), BlockKind.LINE, "cable", null, Face.UP);
        load(new BlockPos(2, 0, 0), BlockKind.CONVERTER, "electric_heater", null, Face.UP);

        long most = 0;
        long heated = 0;
        for (int round = 0; round < 600; round++) {
            run(1_000);
            most = Math.max(most, total());
            heated = Math.max(heated, energy(new BlockPos(2, 0, 0)));
        }

        assertThat(heated).as("power came round to the heater").isPositive();
        assertThat(most).isLessThanOrEqualTo(900_000);
        assertThat(total()).isLessThan(900_000);
    }

    private long energy(BlockPos pos) {
        return blocks.readout(pos).orElseThrow().energy();
    }

    /** What is left of the heat, steam and power in the loop. */
    private long total() {
        BlockPos boiler = new BlockPos(0, 0, 0);
        BlockPos turbine = new BlockPos(3, 0, 0);
        SavedData boiling = blocks.unload(boiler);
        SavedData turning = blocks.unload(turbine);
        ConverterSave kettle =
                ConverterSave.FORMAT.read(boiling).value().value().data();
        ConverterSave engine =
                ConverterSave.FORMAT.read(turning).value().value().data();
        load(boiler, BlockKind.CONVERTER, "boiler", boiling, Face.UP);
        load(turbine, BlockKind.CONVERTER, "turbine", turning, Face.UP);
        long total = (kettle.gas().amount() + engine.gas().amount()) * 2_257
                + kettle.heat()
                + engine.opened()
                + engine.data().energy();
        for (BlockPos pos :
                List.of(new BlockPos(1, 0, 0), new BlockPos(2, 0, 0), new BlockPos(2, 1, 0), new BlockPos(3, 1, 0))) {
            total += energy(pos);
        }
        return total;
    }

    @Test
    void oneConverterOnTheSlowSteamEngineTakesLittle() {
        steam("steam_engine");
        converter(new BlockPos(3, 1, 0), Face.DOWN, new BlockPos(3, 2, 0), new BlockPos(3, 3, 0));

        assertThat(watts()).isCloseTo(150, within(10L));
    }

    /** A boiler on a hot heat pipe, with a gas pipe to the engine. */
    private void steam(String engine) {
        chain(engine, CableData.FORMAT.write(new CableData(2_000_000, java.util.Set.of(), 1_000)));
    }

    private void chain(String engine, SavedData heat) {
        BlockPos boiler = new BlockPos(0, 0, 0);
        BlockPos turning = new BlockPos(3, 0, 0);
        load(
                boiler,
                BlockKind.CONVERTER,
                "boiler",
                ConverterSave.FORMAT.write(new MachineBlock<>(
                        "technicalcore:boiler",
                        Access.NOBODY,
                        new ConverterSave(
                                false,
                                new ConverterData(0, 0),
                                new TankData(OwnRules.WATER, 1_000_000),
                                TankData.EMPTY,
                                0,
                                0))),
                Face.UP);
        load(new BlockPos(1, 0, 0), BlockKind.LINE, "heat_pipe", heat, Face.UP);
        load(turning, BlockKind.CONVERTER, engine, null, Face.UP);
        PlacedBlocksTest.Host pipe = new PlacedBlocksTest.Host();
        pipe.own.put(Face.WEST, boiler);
        pipe.own.put(Face.EAST, turning);
        BlockPos gas = new BlockPos(10, 0, 0);
        blocks.load(gas, BlockKind.PIPE, "technicalcore:pipe", null, Face.UP, pipe);
        blocks.setPipeFace(gas, Face.WEST, PipeFace.of(FaceMode.PULL, Filter.NONE));
        blocks.setPipeFace(gas, Face.EAST, PipeFace.of(FaceMode.PUSH, Filter.NONE));
    }

    private final List<BlockPos> batteries = new ArrayList<>();

    private void converter(BlockPos pos, Face facing, BlockPos cable, BlockPos battery) {
        load(pos, BlockKind.CONVERTER, "converter", null, facing);
        load(cable, BlockKind.LINE, "cable", null, Face.UP);
        load(battery, BlockKind.STORE, "battery", null, Face.UP);
        batteries.add(battery);
    }

    /** A hot pipe with no fire behind it lasts some ten minutes, so this looks at a short stretch. */
    private long watts() {
        return watts(60, 100);
    }

    /** @return the electricity stored per second over that many seconds, after the warm-up */
    private long watts(int warmUp, int seconds) {
        run(warmUp * 1_000);
        emptied();
        long stored = 0;
        for (int i = 0; i < seconds / 50; i++) {
            run(50_000);
            stored += emptied();
        }
        return stored / seconds;
    }

    private long emptied() {
        long stored = 0;
        for (BlockPos pos : batteries) {
            stored += energy(pos);
            blocks.remove(pos);
            load(pos, BlockKind.STORE, "battery", null, Face.UP);
        }
        return stored;
    }

    private int kept(String name) {
        return lists.converters().find("technicalcore:" + name).orElseThrow().kept();
    }

    private void load(BlockPos pos, BlockKind kind, String name, SavedData saved, Face facing) {
        blocks.load(pos, kind, "technicalcore:" + name, saved, facing, new PlacedBlocksTest.Host());
    }

    private void run(int millis) {
        for (int passed = 0; passed < millis; passed += 50) {
            blocks.step(50);
        }
    }
}
