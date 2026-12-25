package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Modifier;
import java.util.List;
import java.util.stream.Stream;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.liquid.ContentEnergy;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** What addons make for our lists. */
class EntriesTest {

    static Stream<Class<?>> madeByAddons() {
        return Stream.of(
                LineType.class,
                StoreType.class,
                SourceType.class,
                ConverterType.class,
                MachineType.class,
                MachineType.Tier.class,
                UpgradeType.class,
                FuelType.class,
                PipeType.class,
                TankType.class,
                ContentKind.class,
                ContentEnergy.class,
                PipeFace.class,
                Filter.class);
    }

    /** With a public constructor, every new field would break the addons that call it. */
    @ParameterizedTest
    @MethodSource("madeByAddons")
    void anEntryHasNoPublicConstructor(Class<?> type) {
        assertThat(List.of(type.getDeclaredConstructors()))
                .noneMatch(constructor -> Modifier.isPublic(constructor.getModifiers()));
    }

    @Test
    void aLineAndAStoreNameTheirKindOfPower() {
        LineType line = LineType.of(PowerKind.ELECTRICITY, 1_000, 10_000);
        StoreType store = StoreType.of(PowerKind.ELECTRICITY, 5_000, 200);

        assertThat(line.kind()).isEqualTo("technicalcore:electricity");
        assertThat(line.capacity()).isEqualTo(1_000);
        assertThat(line.watts()).isEqualTo(10_000);
        assertThat(store.kind()).isEqualTo("technicalcore:electricity");
        assertThat(store.capacity()).isEqualTo(5_000);
        assertThat(store.watts()).isEqualTo(200);
    }

    @Test
    void aSourceHoldsOneSecondOfItsPowerUnlessItSaysMore() {
        SourceType generator = SourceType.of(PowerKind.ELECTRICITY, 3_000);

        assertThat(generator.watts()).isEqualTo(3_000);
        assertThat(generator.capacity()).isEqualTo(3_000);
        assertThat(generator.capacity(9_000).capacity()).isEqualTo(9_000);
        assertThat(generator.capacity()).as("the first one stays as it was").isEqualTo(3_000);
        assertThat(SourceType.of(PowerKind.ELECTRICITY, 20).capacity())
                .as("never below 1,000 J")
                .isEqualTo(1_000);
    }

    @Test
    void aTurningSourceGetsItsPowerFromForceAndSpeed() {
        SourceType engine = SourceType.turning(1_000, 60);

        assertThat(engine.kind()).isEqualTo("technicalcore:rotation");
        assertThat(engine.force()).isEqualTo(1_000);
        assertThat(engine.topSpeed()).isEqualTo(60);
        assertThat(engine.watts()).isEqualTo(1_000);
    }

    @Test
    void refusesWhatCannotWork() {
        assertThatThrownBy(() -> LineType.of(" ", 1, 1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> LineType.of(PowerKind.ELECTRICITY, 0, 1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> StoreType.of(PowerKind.ELECTRICITY, 1, 0)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> SourceType.of(PowerKind.ELECTRICITY, 0)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> SourceType.of(PowerKind.ELECTRICITY, 10_000).capacity(1))
                .as("a buffer smaller than one millisecond of power")
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> SourceType.of(PowerKind.ROTATION, 1_000))
                .as("a shaft needs a force and a speed")
                .isInstanceOf(DomainException.class);
    }

    @Test
    void equalEntriesAreEqual() {
        assertThat(LineType.of(PowerKind.ELECTRICITY, 1, 2))
                .isEqualTo(LineType.of(PowerKind.ELECTRICITY, 1, 2))
                .isNotEqualTo(LineType.of(PowerKind.ELECTRICITY, 1, 3));
        assertThat(SourceType.turning(5, 6)).isEqualTo(SourceType.turning(5, 6)).isNotEqualTo(SourceType.turning(5, 7));
    }
}
