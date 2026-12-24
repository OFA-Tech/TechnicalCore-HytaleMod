package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * A block that burns fuel for electricity.
 *
 * @param capacity joules its buffer holds, at least what one millisecond of burning makes
 * @param watts power it makes
 */
public record GeneratorType(long capacity, long watts) {

    public GeneratorType {
        Guard.inRange(capacity, 1, Cable.MAX, "capacity");
        Guard.inRange(watts, 1, Cable.MAX, "watts");
        if (capacity * 1_000 < watts) {
            throw new DomainException("A buffer of " + capacity + " J is too small for " + watts + " W");
        }
    }
}
