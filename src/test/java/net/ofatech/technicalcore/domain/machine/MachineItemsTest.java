package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import net.ofatech.technicalcore.domain.energy.LineLoad;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.energy.Step;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.save.Loaded;
import net.ofatech.technicalcore.domain.save.SavedData;
import org.junit.jupiter.api.Test;

class MachineItemsTest {

    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 2));
    private static final PlayerId PLACER = PlayerId.of(new UUID(3, 4));

    @Test
    void aBatteryItemCarriesItsChargeToTheNextOwner() {
        Battery battery = new Battery(StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 200), 5_000);

        SavedData item = MachineItems.battery("a:battery", battery.breakUp()).orElseThrow();
        MachineBlock<Long> placed = MachineItems.placed(MachineFormats.BATTERY, item, PLACER)
                .value()
                .value();

        assertThat(placed).isEqualTo(new MachineBlock<>("a:battery", new Access(PLACER, false), 5_000L));
    }

    @Test
    void anEmptyBatteryIsAPlainItemThatStacks() {
        assertThat(MachineItems.battery("a:battery", 0)).isEmpty();
    }

    @Test
    void breakingABatteryTwiceGivesItsChargeOnce() {
        Battery battery = new Battery(StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 200), 5_000);

        assertThat(battery.breakUp()).isEqualTo(5_000);
        assertThat(battery.breakUp()).isZero();
        assertThat(battery.energy()).isZero();
    }

    @Test
    void aGeneratorItemCarriesOnlyItsBurnTime() {
        Generator generator = new Generator(1_000, 1_000, new GeneratorData(4_000, 700, 30));

        SavedData item =
                MachineItems.generator("a:generator", generator.breakUp()).orElseThrow();
        MachineBlock<GeneratorData> placed = MachineItems.placed(MachineFormats.GENERATOR, item, PLACER)
                .value()
                .value();

        assertThat(placed.data()).isEqualTo(new GeneratorData(4_000, 0, 0));
        assertThat(placed.access()).isEqualTo(new Access(PLACER, false));
        assertThat(MachineItems.generator("a:generator", generator.breakUp())).isEmpty();
    }

    @Test
    void aGeneratorWithoutFuelIsAPlainItemEvenIfItsBufferWasFull() {
        assertThat(MachineItems.generator("a:generator", new Generator.Broken(0, 1_000)))
                .isEmpty();
    }

    @Test
    void theItemDoesNotNameTheOldOwner() {
        SavedData first = MachineItems.battery("a:battery", 5_000).orElseThrow();

        assertThat(first.values()).doesNotContainKey("Owner");
    }

    @Test
    void anItemFromANewerVersionStaysUntouchedWhenPlaced() {
        SavedData newer = new SavedData(99, Map.of("Owner", OWNER.toString(), "Charge", 5L));

        Loaded<MachineBlock<Long>> placed = MachineItems.placed(MachineFormats.BATTERY, newer, PLACER);

        assertThat(placed.value().error().code()).isEqualTo("Save.Newer");
        assertThat(placed.saved()).isEqualTo(newer);
    }

    @Test
    void aBatteryAboveALoweredLimitKeepsItsChargeAndOnlyGives() {
        Battery battery = new Battery(StoreType.of(PowerKind.ELECTRICITY, 1_000, 200), 5_000);

        assertThat(battery.battery(Step.first(1_000))).isEqualTo(new LineLoad.Battery(5_000, 5_000, 200));
        battery.change(-200);
        assertThat(battery.energy()).isEqualTo(4_800);
    }
}
