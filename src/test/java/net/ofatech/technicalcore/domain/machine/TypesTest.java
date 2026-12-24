package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import net.ofatech.technicalcore.domain.guard.DomainException;
import org.junit.jupiter.api.Test;

class TypesTest {

    private static final MachineType.Tier FIRST = new MachineType.Tier(1_000, 500, Map.of());
    private static final MachineType.Tier SECOND = new MachineType.Tier(2_000, 1_000, Map.of("Ingot_Iron", 4));
    private static final MachineType FURNACE = new MachineType("Furnace", List.of(FIRST, SECOND), 1);

    @Test
    void aMachineKnowsItsTiers() {
        assertThat(FURNACE.tier(1)).isEqualTo(FIRST);
        assertThat(FURNACE.tier(2)).isEqualTo(SECOND);
        assertThat(FURNACE.next(1)).contains(SECOND);
        assertThat(FURNACE.next(2)).isEmpty();
    }

    @Test
    void aSavedTierThatNoLongerExistsCountsAsTheHighestOneLeft() {
        assertThat(FURNACE.tier(5)).isEqualTo(SECOND);
        assertThat(FURNACE.next(5)).isEmpty();
    }

    @Test
    void aMachineThatCouldNeverWorkIsRefused() {
        refused(() -> new MachineType(" ", List.of(FIRST), 0));
        refused(() -> new MachineType("Furnace", List.of(), 0));
        refused(() -> new MachineType("Furnace", List.of(FIRST), -1));
        refused(() -> new MachineType.Tier(0, 500, Map.of()));
        refused(() -> new MachineType.Tier(1_000, 0, Map.of()));
        refused(() -> new MachineType.Tier(1_000, 500, Map.of("Ingot_Iron", 0)));
    }

    @Test
    void theFirstTierCannotHaveAPriceBecauseNobodyWouldPayIt() {
        refused(() -> new MachineType("Furnace", List.of(SECOND), 0));
    }

    @Test
    void aGeneratorNeedsRoomForWhatItMakes() {
        assertThat(new GeneratorType(1_000, 1_000).watts()).isEqualTo(1_000);
        refused(() -> new GeneratorType(1, 1_001));
        refused(() -> new GeneratorType(1_000, 0));
    }

    @Test
    void aBatteryNeedsACapacityAndAPower() {
        assertThat(new BatteryType(1_000_000, 2_000).capacity()).isEqualTo(1_000_000);
        refused(() -> new BatteryType(0, 2_000));
        refused(() -> new BatteryType(1_000_000, 0));
    }

    @Test
    void anUpgradeMakesAMachineFasterByPercent() {
        assertThat(new UpgradeType("Upgrade_Speed", 50).speedPercent()).isEqualTo(50);
        refused(() -> new UpgradeType(" ", 50));
        refused(() -> new UpgradeType("Upgrade_Speed", 0));
        refused(() -> new UpgradeType("Upgrade_Speed", 1_001));
    }

    @Test
    void aFuelNamesItsItemAndBurnsForSomeTime() {
        assertThat(new FuelType("Oil_Bucket", 60_000).burnMillis()).isEqualTo(60_000);
        refused(() -> new FuelType(" ", 60_000));
        refused(() -> new FuelType("Oil_Bucket", 0));
        refused(() -> new FuelType("Oil_Bucket", Long.MAX_VALUE));
    }

    @Test
    void numbersLargeEnoughToOverflowAreRefused() {
        refused(() -> new MachineType.Tier(Long.MAX_VALUE, 500, Map.of()));
        refused(() -> new GeneratorType(Long.MAX_VALUE, 1_000));
        refused(() -> new BatteryType(Long.MAX_VALUE, 2_000));
    }

    private static void refused(Runnable making) {
        assertThatThrownBy(making::run).isInstanceOf(DomainException.class);
    }
}
