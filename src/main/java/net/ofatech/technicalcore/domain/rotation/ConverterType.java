package net.ofatech.technicalcore.domain.rotation;

import java.util.List;
import java.util.Objects;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.line.Face;

/** A block that turns rotation into electricity, or back once it is switched. */
public final class ConverterType {
    private final long capacity;
    private final long force;
    private final int topSpeed;

    private ConverterType(long capacity, long force, int topSpeed) {
        Guard.inRange(capacity, 1, Engine.MAX_FORCE, "capacity");
        new Engine(1, force, topSpeed);
        this.capacity = capacity;
        this.force = force;
        this.topSpeed = topSpeed;
    }

    /**
     * @param capacity joules its buffer holds
     * @param force joules per turn it takes from a shaft or gives to one
     * @param topSpeed turns per minute it can turn a shaft with
     */
    public static ConverterType of(long capacity, long force, int topSpeed) {
        return new ConverterType(capacity, force, topSpeed);
    }

    public long capacity() {
        return capacity;
    }

    public long force() {
        return force;
    }

    public int topSpeed() {
        return topSpeed;
    }

    /** @return the power at its top speed */
    public long watts() {
        return FuelEngine.watts(new Engine(1, force, topSpeed));
    }

    public Engine engine(Face facing) {
        return new Engine(facing.sign(), force, topSpeed);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ConverterType type
                && type.capacity == capacity
                && type.force == force
                && type.topSpeed == topSpeed;
    }

    @Override
    public int hashCode() {
        return Objects.hash(capacity, force, topSpeed);
    }

    @Override
    public String toString() {
        return "ConverterType" + List.of(capacity, force, topSpeed);
    }
}
