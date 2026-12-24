package net.ofatech.technicalcore.domain.energy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SharesTest {

    @Test
    void splitsByWeight() {
        assertThat(Shares.split(60, new long[] {1, 2, 3})).containsExactly(10, 20, 30);
    }

    @Test
    void theRemainderGoesOneByOneInOrder() {
        assertThat(Shares.split(11, new long[] {1, 1, 1})).containsExactly(4, 4, 3);
    }

    @Test
    void aZeroWeightGetsNothingEvenFromTheRemainder() {
        assertThat(Shares.split(5, new long[] {0, 1, 1})).containsExactly(0, 3, 2);
    }

    @Test
    void nobodyGetsMoreThanTheyAskedFor() {
        assertThat(Shares.split(4, new long[] {1, 1, 3})).containsExactly(1, 1, 2);
    }

    @Test
    void largeNumbersDoNotOverflow() {
        long huge = 1_000_000_000_000_000L;

        assertThat(Shares.split(huge + 1, new long[] {huge, huge})).containsExactly(huge / 2 + 1, huge / 2);
    }

    @Test
    void noWeightsGiveNothing() {
        assertThat(Shares.split(0, new long[] {0, 0})).containsExactly(0, 0);
        assertThat(Shares.split(0, new long[0])).isEmpty();
    }
}
