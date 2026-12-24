package net.ofatech.technicalcore.domain.energy;

import net.ofatech.technicalcore.domain.guard.DomainException;

/**
 * What one block of a line can do.
 *
 * @param capacity joules it holds, or for heat the joules that make it one degree warmer
 * @param watts power it carries
 * @param milliwattsLost what it loses to the air for each degree; only for heat
 */
public record Cable(long capacity, long watts, long milliwattsLost) {

    /** Keeps the sum of a very long line far away from overflowing. */
    public static final long MAX = 1_000_000_000_000L;

    private static final long MAX_LOSS = 1_000_000_000;

    public Cable {
        if (capacity < 1 || capacity > MAX || watts < 1 || watts > MAX) {
            throw new DomainException("A cable needs a capacity and a power between 1 and " + MAX);
        }
        if (milliwattsLost < 0 || milliwattsLost > MAX_LOSS) {
            throw new DomainException("A loss must be between 0 and " + MAX_LOSS + " milliwatts per degree");
        }
    }

    public Cable(long capacity, long watts) {
        this(capacity, watts, 0);
    }
}
