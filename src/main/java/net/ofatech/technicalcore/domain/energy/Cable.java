package net.ofatech.technicalcore.domain.energy;

import net.ofatech.technicalcore.domain.guard.DomainException;

/**
 * What one cable can do.
 *
 * @param capacity joules it holds
 * @param watts power it carries
 */
public record Cable(long capacity, long watts) {

    /** Keeps the sum of a very long line far away from overflowing. */
    public static final long MAX = 1_000_000_000_000L;

    public Cable {
        if (capacity < 1 || capacity > MAX || watts < 1 || watts > MAX) {
            throw new DomainException("A cable needs a capacity and a power between 1 and " + MAX);
        }
    }
}
