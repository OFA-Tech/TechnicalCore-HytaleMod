package net.ofatech.technicalcore.domain.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import net.ofatech.technicalcore.domain.guard.DomainException;
import org.junit.jupiter.api.Test;

class ShareTest {

    @Test
    void isBetweenNothingAndEverything() {
        assertThat(Share.of(0).thousandths()).isZero();
        assertThat(Share.of(1_000)).isEqualTo(Share.FULL);
        assertThatThrownBy(() -> Share.of(-1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> Share.of(1_001)).isInstanceOf(DomainException.class);
    }

    @Test
    void nothingComesWithAReason() {
        assertThat(Share.none("mymod.noSky").thousandths()).isZero();
        assertThat(Share.none("mymod.noSky").reason()).contains("mymod.noSky");
        assertThat(Share.of(300).reason()).isEmpty();
        assertThatThrownBy(() -> Share.none(" ")).isInstanceOf(DomainException.class);
    }

    @Test
    void takesItsPartOfANumberAndRoundsDown() {
        assertThat(Share.of(500).part(3)).isEqualTo(1);
        assertThat(Share.FULL.part(1_000_000_000_000L)).isEqualTo(1_000_000_000_000L);
    }
}
