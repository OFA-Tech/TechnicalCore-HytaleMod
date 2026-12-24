package net.ofatech.technicalcore.domain.rotation;

import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.line.Face;

/**
 * A block that turns rotation into electricity, or back once it is switched.
 *
 * @param capacity joules its buffer holds
 * @param force joules per turn it takes from a shaft or gives to one
 * @param topSpeed turns per minute it can turn a shaft with
 */
public record ConverterType(long capacity, long force, int topSpeed) {

    public ConverterType {
        Guard.inRange(capacity, 1, Engine.MAX_FORCE, "capacity");
        new Engine(1, force, topSpeed);
    }

    /** @return the power at its top speed */
    public long watts() {
        return FuelEngine.watts(new Engine(1, force, topSpeed));
    }

    public Engine engine(Face facing) {
        return new Engine(facing.sign(), force, topSpeed);
    }
}
