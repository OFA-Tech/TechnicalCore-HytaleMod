package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import net.ofatech.technicalcore.domain.machine.Surroundings.Liquid;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class HytaleSurroundingsTest {

    @ParameterizedTest
    @CsvSource({"0, 0", "0.25, 250", "1, 1000", "-0.1, 0", "1.2, 1000", "NaN, 0"})
    void daylightIsAlwaysBetweenNothingAndFull(double factor, int thousandths) {
        assertThat(HytaleSurroundings.daylight(factor)).isEqualTo(thousandths);
    }

    @Test
    void theSkyIsFreeWhenNothingOpaqueIsAboveTheBlock() {
        assertThat(HytaleSurroundings.openSky(64, 63)).isTrue();
        assertThat(HytaleSurroundings.openSky(64, 64)).as("the block itself").isTrue();
        assertThat(HytaleSurroundings.openSky(64, 65)).isFalse();
        assertThat(HytaleSurroundings.openSky(-10, Integer.MIN_VALUE))
                .as("empty column")
                .isTrue();
    }

    @ParameterizedTest
    @CsvSource({
        "Water, sciencecore:water, true",
        "Water_NoRegen, sciencecore:water, true",
        "Water_Source, sciencecore:water, false",
        "Water_Source_NoRegen, sciencecore:water, false",
        "Water_Finite, sciencecore:water, false",
        "Lava, sciencecore:lava, true",
        "Lava_Source, sciencecore:lava, false"
    })
    void aSourceAndAPuddleDoNotFlow(String fluid, String id, boolean flowing) {
        assertThat(HytaleSurroundings.liquid(fluid, name -> Optional.of(id))).contains(new Liquid(id, flowing));
    }

    @Test
    void aLiquidThatIsNoKnownMaterialCountsAsNotThere() {
        assertThat(HytaleSurroundings.liquid("Tar", name -> Optional.empty())).isEmpty();
    }
}
