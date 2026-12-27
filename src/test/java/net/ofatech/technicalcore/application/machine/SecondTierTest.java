package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.ports.mods.MaterialValues;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeSettings;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SecondTierTest {

    private final FakeSettings settings = new FakeSettings();
    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private PlacedBlocks<String> blocks;

    private void start() {
        new OwnBlocks(lists, settings.api, MaterialValues.NONE).setup(null);
        blocks = new PlacedBlocks<>("world", "", lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log);
    }

    private PlacedBlocksTest.Host load(int x, BlockKind kind, String own) {
        PlacedBlocksTest.Host host = new PlacedBlocksTest.Host();
        blocks.load(new BlockPos(x, 0, 0), kind, "technicalcore:" + own, null, Face.EAST, host);
        return host;
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private long energy(int x) {
        return blocks.readout(new BlockPos(x, 0, 0)).orElseThrow().energy();
    }

    @ParameterizedTest
    @CsvSource({"generator, 1000, 4000", "reinforced_generator, 4000, 4000"})
    void theSecondGeneratorBurnsFourTimesAsFastAndAFuelGivesTheSameEnergy(String own, long inASecond, long inAll) {
        start();
        PlacedBlocksTest.Host host = load(0, BlockKind.SOURCE, own);
        host.fuel = 1;

        load(1, BlockKind.LINE, "reinforced_cable");
        load(2, BlockKind.STORE, "reinforced_battery");

        run(1_000);
        assertThat(energy(0) + energy(1) + energy(2)).isEqualTo(inASecond);

        run(10_000);
        assertThat(energy(0) + energy(1) + energy(2)).isEqualTo(inAll);
    }

    @Test
    void theSecondCableBatteryAndHeatPipeCarryFourTimesAsMuch() {
        start();

        assertThat(lists.lines().find("technicalcore:reinforced_cable"))
                .contains(LineType.of(PowerKind.ELECTRICITY, 4_000, 40_000));
        assertThat(lists.stores().find("technicalcore:reinforced_battery"))
                .contains(StoreType.of(PowerKind.ELECTRICITY, 4_000_000, 8_000));
        assertThat(lists.lines().find("technicalcore:reinforced_heat_pipe"))
                .contains(LineType.of(PowerKind.HEAT, 200, 40_000).loses(100));
    }

    @ParameterizedTest
    @CsvSource({"cable, 500", "reinforced_cable, 2000"})
    void aLineRunsAtItsWeakestCable(String second, long inASecond) {
        settings.values.put("technicalcore:cable-watts", 500);
        start();
        load(0, BlockKind.SOURCE, "reinforced_generator").fuel = 100;
        load(1, BlockKind.LINE, "reinforced_cable");
        load(2, BlockKind.LINE, second);
        load(3, BlockKind.STORE, "reinforced_battery");

        run(20_000);
        long before = energy(3);
        run(1_000);

        assertThat(energy(3) - before).isEqualTo(inASecond);
    }

    @ParameterizedTest
    @CsvSource({"solar_panel", "hand_crank", "engine"})
    void onlyASourceThatBurnsHytalesFuelAndTurnsNoShaftCanBeFaster(String own) {
        start();
        var source = lists.sources().find("technicalcore:" + own).orElseThrow();

        assertThatThrownBy(() -> source.faster(4)).isInstanceOf(DomainException.class);
    }

    @ParameterizedTest
    @CsvSource({"generator, 1000", "reinforced_generator, 4000"})
    void theSecondGeneratorsBufferIsFourTimesAsBig(String own, long held) {
        start();
        load(0, BlockKind.SOURCE, own).fuel = 100;

        run(10_000);

        assertThat(energy(0)).isEqualTo(held);
    }
}
