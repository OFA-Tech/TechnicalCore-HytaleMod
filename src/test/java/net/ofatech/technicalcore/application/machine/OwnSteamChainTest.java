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
        new OwnBlocks(lists, new FakeSettings().api).setup(null);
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

    @Test
    void oneConverterOnTheSlowSteamEngineTakesLittle() {
        steam("steam_engine");
        converter(new BlockPos(3, 1, 0), Face.DOWN, new BlockPos(3, 2, 0), new BlockPos(3, 3, 0));

        assertThat(watts()).isCloseTo(150, within(10L));
    }

    /** A boiler on a hot heat pipe, with a gas pipe to the engine. */
    private void steam(String engine) {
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
                                0))),
                Face.UP);
        load(
                new BlockPos(1, 0, 0),
                BlockKind.LINE,
                "heat_pipe",
                CableData.FORMAT.write(new CableData(2_000_000, java.util.Set.of(), 1_000)),
                Face.UP);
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

    /** @return the electricity stored per second over 100 s, after 60 s to get going */
    private long watts() {
        run(60_000);
        long before = stored();
        run(100_000);
        return (stored() - before) / 100;
    }

    private long stored() {
        return batteries.stream()
                .mapToLong(pos -> blocks.readout(pos).orElseThrow().energy())
                .sum();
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
