package net.ofatech.technicalcore.domain.guard;

import java.time.Duration;
import java.util.function.LongSupplier;
import net.ofatech.technicalcore.domain.ports.system.Log;

/** A failure that comes back run after run is written in full once, then in at most one line a minute. */
public final class RepeatedFailure {

    private static final long MINUTE = Duration.ofMinutes(1).toNanos();

    private final LongSupplier nanos;
    private boolean told;
    private long at;

    /** @param nanos a clock that never goes back */
    public RepeatedFailure(LongSupplier nanos) {
        this.nanos = nanos;
    }

    /** Never throws: a timer whose log fails has to go on. */
    public void log(Log log, String action, Throwable failure) {
        try {
            long now = nanos.getAsLong();
            if (!told) {
                log.error("Failed to " + action, failure);
                told = true;
                at = now;
            } else if (now - at >= MINUTE) {
                at = now;
                log.warn("Still failing to " + action + ": " + failure);
            }
        } catch (Throwable broken) {
            // Nothing is left to say it with.
        }
    }
}
