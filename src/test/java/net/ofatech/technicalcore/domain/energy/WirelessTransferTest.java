package net.ofatech.technicalcore.domain.energy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

class WirelessTransferTest {

    @Test
    void powerArrivesMinusTheLoss() {
        var moved = WirelessTransfer.plan(new long[] {1_000}, new long[] {2_000}, 10);

        assertThat(moved.taken()).containsExactly(1_000);
        assertThat(moved.given()).containsExactly(900);
    }

    @Test
    void theLossIsRoundedUp() {
        var moved = WirelessTransfer.plan(new long[] {15}, new long[] {100}, 10);

        assertThat(moved.taken()).containsExactly(15);
        assertThat(moved.given()).containsExactly(13);
    }

    @Test
    void nothingMoreIsTakenThanTheReceiversHaveRoomFor() {
        var moved = WirelessTransfer.plan(new long[] {2_000}, new long[] {90}, 10);

        assertThat(moved.taken()).containsExactly(100);
        assertThat(moved.given()).containsExactly(90);
    }

    @Test
    void twoReceiversSplitEvenly() {
        var moved = WirelessTransfer.plan(new long[] {1_000, 1_000}, new long[] {2_000, 2_000}, 10);

        assertThat(moved.taken()).containsExactly(1_000, 1_000);
        assertThat(moved.given()).containsExactly(900, 900);
    }

    @Test
    void energyNeverGrows() {
        Random random = new Random(1);
        for (int run = 0; run < 2_000; run++) {
            long[] buffers = random.longs(random.nextInt(4), 0, 3_000).toArray();
            long[] rooms = random.longs(random.nextInt(4), 0, 3_000).toArray();
            int loss = random.nextInt(91);

            var moved = WirelessTransfer.plan(buffers, rooms, loss);

            long taken = Arrays.stream(moved.taken()).sum();
            long given = Arrays.stream(moved.given()).sum();
            assertThat(given * 100).isLessThanOrEqualTo(taken * (100 - loss));
            for (int i = 0; i < buffers.length; i++) {
                assertThat(moved.taken()[i]).isBetween(0L, buffers[i]);
            }
            for (int i = 0; i < rooms.length; i++) {
                assertThat(moved.given()[i]).isBetween(0L, rooms[i]);
            }
        }
    }
}
