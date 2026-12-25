package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.rule.Fuel;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.domain.rule.SourceRule;
import org.junit.jupiter.api.Test;

class TypesTest {

    private static final MachineType.Tier FIRST = MachineType.Tier.of(1_000, 500, Map.of());
    private static final MachineType.Tier SECOND = MachineType.Tier.of(2_000, 1_000, Map.of("Ingot_Iron", 4));
    private static final MachineType FURNACE = MachineType.of("Furnace", List.of(FIRST, SECOND), 1);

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
        refused(() -> MachineType.of(" ", List.of(FIRST), 0));
        refused(() -> MachineType.of("Furnace", List.of(), 0));
        refused(() -> MachineType.of("Furnace", List.of(FIRST), -1));
        refused(() -> MachineType.Tier.of(0, 500, Map.of()));
        refused(() -> MachineType.Tier.of(1_000, 0, Map.of()));
        refused(() -> MachineType.Tier.of(1_000, 500, Map.of("Ingot_Iron", 0)));
    }

    @Test
    void theFirstTierCannotHaveAPriceBecauseNobodyWouldPayIt() {
        refused(() -> MachineType.of("Furnace", List.of(SECOND), 0));
    }

    @Test
    void aGeneratorNeedsRoomForWhatItMakes() {
        assertThat(SourceType.of(PowerKind.ELECTRICITY, 1_000).capacity(1_000).watts())
                .isEqualTo(1_000);
        refused(() -> SourceType.of(PowerKind.ELECTRICITY, 1_001).capacity(1));
        refused(() -> SourceType.of(PowerKind.ELECTRICITY, 0).capacity(1_000));
    }

    @Test
    void aBatteryNeedsACapacityAndAPower() {
        assertThat(StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 2_000).capacity())
                .isEqualTo(1_000_000);
        refused(() -> StoreType.of(PowerKind.ELECTRICITY, 0, 2_000));
        refused(() -> StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 0));
    }

    @Test
    void anUpgradeMakesAMachineFasterByPercent() {
        assertThat(UpgradeType.of("Upgrade_Speed", 50).speedPercent()).isEqualTo(50);
        refused(() -> UpgradeType.of(" ", 50));
        refused(() -> UpgradeType.of("Upgrade_Speed", 0));
        refused(() -> UpgradeType.of("Upgrade_Speed", 1_001));
    }

    @Test
    void aFuelNamesItsItemAndBurnsForSomeTime() {
        assertThat(FuelType.of("Oil_Bucket", 60_000).burnMillis()).isEqualTo(60_000);
        refused(() -> FuelType.of(" ", 60_000));
        refused(() -> FuelType.of("Oil_Bucket", 0));
        refused(() -> FuelType.of("Oil_Bucket", Long.MAX_VALUE));
    }

    @Test
    void aPipeBringsABurnerOnlyTheFuelsItsEntryNames() {
        SourceRule rule = view -> Share.FULL;
        SourceType burner = SourceType.of(PowerKind.ELECTRICITY, 1_000).burner(rule);
        assertThat(burner.takes("Wood", () -> true)).isFalse();

        SourceType rods = burner.fuelItems("mymod_rod").capacity(5_000);
        assertThat(rods.takes("mymod_rod", () -> false)).isTrue();
        assertThat(rods.takes("Wood", () -> true)).isFalse();

        SourceType plain = SourceType.of(PowerKind.ELECTRICITY, 1_000);
        assertThat(plain.takes("Wood", () -> true)).isTrue();
        assertThat(plain.takes("Stone", () -> false)).isFalse();
        assertThat(plain.rule(rule).takes("Wood", () -> true)).isFalse();
        assertThat(SourceType.turnedByHand(200, 30, 2_000).takes("Wood", () -> true))
                .isFalse();

        refused(() -> plain.fuelItems("mymod_rod"));
        refused(() -> burner.fuelItems(" "));
        refused(() -> burner.fuelItems());
    }

    @Test
    void aFuelNamesAnItemAndSomeJoules() {
        assertThat(Fuel.item("rod", 1).joules()).isEqualTo(1);
        assertThat(Fuel.item("rod", 1_000_000_000_000L).joules()).isEqualTo(1_000_000_000_000L);
        refused(() -> Fuel.item("rod", 0));
        refused(() -> Fuel.item("rod", 1_000_000_000_001L));
        refused(() -> Fuel.item(" ", 1_000));
        refused(() -> Fuel.item(null, 1_000));
    }

    @Test
    void numbersLargeEnoughToOverflowAreRefused() {
        refused(() -> MachineType.Tier.of(Long.MAX_VALUE, 500, Map.of()));
        refused(() -> SourceType.of(PowerKind.ELECTRICITY, 1_000).capacity(Long.MAX_VALUE));
        refused(() -> StoreType.of(PowerKind.ELECTRICITY, Long.MAX_VALUE, 2_000));
    }

    private static void refused(Runnable making) {
        assertThatThrownBy(making::run).isInstanceOf(DomainException.class);
    }
}
