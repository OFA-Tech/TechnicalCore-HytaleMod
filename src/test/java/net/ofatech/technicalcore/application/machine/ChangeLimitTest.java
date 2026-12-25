package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ChangeLimitTest {

    private final AtomicLong nanos = new AtomicLong();
    private final ChangeLimit limit = new ChangeLimit(nanos::get);

    @Test
    void eightInATickAndAHundredInASecond() {
        assertThat(granted(limit.tick())).isEqualTo(8);
        long rest =
                IntStream.range(0, 20).mapToLong(tick -> granted(limit.tick())).sum();
        assertThat(rest).isEqualTo(92);

        nanos.addAndGet(1_000_000_000);

        assertThat(granted(limit.tick())).isEqualTo(8);
    }

    private static long granted(BooleanSupplier room) {
        return IntStream.range(0, 30).filter(i -> room.getAsBoolean()).count();
    }
}
