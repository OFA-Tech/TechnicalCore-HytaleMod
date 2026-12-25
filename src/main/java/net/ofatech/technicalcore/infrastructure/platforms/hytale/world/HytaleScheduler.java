package net.ofatech.technicalcore.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.server.core.task.TaskRegistry;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongSupplier;
import net.ofatech.technicalcore.domain.guard.RepeatedFailure;
import net.ofatech.technicalcore.domain.ports.game.Scheduler;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.rule.RuleCalls;

/** Schedules through the plugin's task registry, so Hytale cancels every task on unload. */
public final class HytaleScheduler implements Scheduler {

    private final TaskRegistry tasks;
    private final Log log;
    // Hytale runs timed tasks in parallel since 0.8; the services behind them expect one at a time.
    private final ReentrantLock turn = new ReentrantLock(true);

    private final LongSupplier nanos;

    public HytaleScheduler(TaskRegistry tasks, Log log) {
        this(tasks, log, System::nanoTime);
    }

    HytaleScheduler(TaskRegistry tasks, Log log, LongSupplier nanos) {
        this.tasks = tasks;
        this.log = log;
        this.nanos = nanos;
    }

    @Override
    public ScheduledTask schedule(Duration initialDelay, Duration period, Runnable work) {
        var future = tasks.scheduleAtFixedRate(
                safe(work, true), initialDelay.toMillis(), period.toMillis(), TimeUnit.MILLISECONDS);
        return () -> future.cancel(false);
    }

    @Override
    public ScheduledTask runLater(Duration delay, Runnable work) {
        var future = tasks.schedule(safe(work, false), delay.toMillis(), TimeUnit.MILLISECONDS);
        return () -> future.cancel(false);
    }

    Runnable safe(Runnable work, boolean repeating) {
        RepeatedFailure failures = new RepeatedFailure(nanos);
        return () -> {
            turn.lock();
            try {
                work.run();
            } catch (Throwable e) {
                failures.log(log, "run a scheduled task", e);
                // Hytale never runs a repeating task again after a run that threw, so even a fatal error stays here.
                if (!repeating) {
                    RuleCalls.rethrowIfTheMachines(e);
                }
            } finally {
                turn.unlock();
            }
        };
    }
}
