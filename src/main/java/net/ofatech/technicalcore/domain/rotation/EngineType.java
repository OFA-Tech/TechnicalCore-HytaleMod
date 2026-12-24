package net.ofatech.technicalcore.domain.rotation;

import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.line.Face;

/**
 * A block that burns fuel to turn a shaft.
 *
 * @param capacity joules its buffer holds; it starts when the buffer is full
 * @param force joules per turn it gives
 * @param topSpeed turns per minute; above this it gives nothing
 */
public record EngineType(long capacity, long force, int topSpeed) {

    public EngineType {
        Guard.inRange(capacity, 1, Engine.MAX_FORCE, "capacity");
        long watts = FuelEngine.watts(new Engine(1, force, topSpeed));
        if (capacity * 1_000 < watts) {
            throw new DomainException("A buffer of " + capacity + " J is too small for " + watts + " W");
        }
    }

    /** @return the power at its top speed */
    public long watts() {
        return FuelEngine.watts(new Engine(1, force, topSpeed));
    }

    /** @param facing engines of one line that face the same way help each other */
    public Engine engine(Face facing) {
        return new Engine(facing.sign(), force, topSpeed);
    }
}
