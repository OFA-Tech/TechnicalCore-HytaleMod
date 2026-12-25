package net.ofatech.technicalcore.infrastructure.platforms.hytale.world;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import net.ofatech.technicalcore.application.runtime.ModRuntime;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.fakes.FakePlatform;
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
    void aFirstLineThatCouldNotBeWrittenIsWrittenTheNextTime() {
        Runnable task = scheduler.safe(
                () -> {
                    throw new IllegalStateException("x");
                },
                true);

        log.errorFails = true;
        task.run();
        log.errorFails = false;
        task.run();

        assertThat(log.lines).singleElement().asString().startsWith("ERROR");
    }

    @Test
    void aRepeatingTaskOfTheModThatRunsOutOfMemoryIsNamed() {
        FakePlatform platform = new FakePlatform();
        ModRuntime runtime = new ModRuntime(platform, HytaleSchedulerTest.class.getClassLoader());
        runtime.setup();
        runtime.start();
        platform.playerData.flushError = new OutOfMemoryError("full");
        Runnable task = scheduler.safe(platform.scheduler.entries.getFirst().work, true);

        task.run();
        task.run();

        assertThat(platform.log.lines)
                .filteredOn(line -> line.contains("PlayerDataFlushTask"))
                .hasSize(1);
        platform.playerData.flushError = null;
        runtime.shutdown();
    }

    @Test
    void theDefaultClockIsTheOneThatNeverGoesBack() {
        long before = System.nanoTime();

        long read = new HytaleScheduler(null, log).nanos.getAsLong();

        assertThat(read).isBetween(before, System.nanoTime());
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
