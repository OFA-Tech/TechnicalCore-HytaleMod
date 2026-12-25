package net.ofatech.technicalcore.infrastructure.platforms.hytale.world;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class HytaleSchedulerTest {

    private final RecordingLog log = new RecordingLog();
    private long now;
    private final HytaleScheduler scheduler = new HytaleScheduler(null, log, () -> now);

    @Test
    void aRepeatingTaskGoesOnAfterTheMachinesOwnError() {
        Runnable task = scheduler.safe(
                () -> {
                    throw new OutOfMemoryError("full");
                },
                true);

        task.run();
        task.run();

        assertThat(log.lines).singleElement().asString().startsWith("ERROR");
    }

    @Test
    void aTaskThatRunsOnceStillPassesTheMachinesOwnErrorOn() {
        Runnable task = scheduler.safe(
                () -> {
                    throw new InternalError("broken");
                },
                false);

        assertThatThrownBy(task::run).isInstanceOf(InternalError.class);
        assertThat(log.lines).hasSize(1);
    }

    @Test
    void afterTheFirstLineThereIsOneAMinute() {
        Runnable task = scheduler.safe(
                () -> {
                    throw new NoClassDefFoundError("gone");
                },
                true);

        task.run();
        now += Duration.ofSeconds(59).toNanos();
        task.run();
        assertThat(log.lines).hasSize(1);

        now += Duration.ofSeconds(1).toNanos();
        task.run();
        assertThat(log.lines).hasSize(2);
    }

    @Test
    void aLogThatFailsEndsNoTask() {
        Log broken = new Log() {
            @Override
            public void info(String message) {
                throw new IllegalStateException();
            }

            @Override
            public void warn(String message) {
                throw new IllegalStateException();
            }

            @Override
            public void error(String message, Throwable cause) {
                throw new IllegalStateException();
            }

            @Override
            public void debug(String message) {
                throw new IllegalStateException();
            }
        };
        int[] runs = {0};
        Runnable task = new HytaleScheduler(null, broken, () -> now)
                .safe(
                        () -> {
                            runs[0]++;
                            throw new IllegalStateException("x");
                        },
                        true);

        task.run();
        task.run();

        assertThat(runs[0]).isEqualTo(2);
    }
}
