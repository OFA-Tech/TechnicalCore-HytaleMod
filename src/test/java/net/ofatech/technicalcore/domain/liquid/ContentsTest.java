package net.ofatech.technicalcore.domain.liquid;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ContentsTest {

    @Test
    void oneDecimalNeverRoundedUpToFullAndNeverNothingWhileSomethingIsInside() {
        assertThat(Contents.shown(0, 1_000)).isEqualTo("0");
        assertThat(Contents.shown(1, 1_000)).isEqualTo("0.1");
        assertThat(Contents.shown(900, 1_000)).isEqualTo("0.9");
        assertThat(Contents.shown(999, 1_000)).isEqualTo("0.9");
        assertThat(Contents.shown(1_000, 1_000)).isEqualTo("1");
        assertThat(Contents.shown(16_050, 1_000)).isEqualTo("16");
        assertThat(Contents.shown(1_999, 1_000)).isEqualTo("1.9");
    }
}
