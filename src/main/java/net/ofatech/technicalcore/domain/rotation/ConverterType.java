package net.ofatech.technicalcore.domain.rotation;

import java.util.Optional;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.rule.ConverterRule;

/** A block that turns rotation into electricity, or back once it is switched. */
public final class ConverterType {

    private static final int KEPT = 900;

    private record Values(long capacity, long force, int topSpeed, int kept, ConverterRule rule) {}

    private final Values values;

    private ConverterType(Values values) {
        Guard.inRange(values.capacity, 1, Engine.MAX_FORCE, "capacity");
        Guard.inRange(values.kept, 1, 1_000, "kept");
        new Engine(1, values.force, values.topSpeed);
        this.values = values;
    }

    /**
     * One that keeps 90% of the energy.
     *
     * @param capacity joules its buffer holds
     * @param force joules per turn it takes from a shaft or gives to one
     * @param topSpeed turns per minute it can turn a shaft with
     */
    public static ConverterType of(long capacity, long force, int topSpeed) {
        return new ConverterType(new Values(capacity, force, topSpeed, KEPT, null));
    }

    /** @param thousandths how much of the energy is left after converting, 1 to 1,000 */
    public ConverterType kept(int thousandths) {
        return new ConverterType(new Values(values.capacity, values.force, values.topSpeed, thousandths, values.rule));
    }

    /** @param rule slows it down */
    public ConverterType rule(ConverterRule rule) {
        Guard.notNull(rule, "rule");
        return new ConverterType(new Values(values.capacity, values.force, values.topSpeed, values.kept, rule));
    }

    public long capacity() {
        return values.capacity;
    }

    public long force() {
        return values.force;
    }

    public int topSpeed() {
        return values.topSpeed;
    }

    public int kept() {
        return values.kept;
    }

    public Optional<ConverterRule> rule() {
        return Optional.ofNullable(values.rule);
    }

    /** @return the power at its top speed */
    public long watts() {
        return FuelEngine.watts(new Engine(1, values.force, values.topSpeed));
    }

    public Engine engine(Face facing) {
        return new Engine(facing.sign(), values.force, values.topSpeed);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ConverterType type && type.values.equals(values);
    }

    @Override
    public int hashCode() {
        return values.hashCode();
    }

    @Override
    public String toString() {
        return "ConverterType" + values;
    }
}
