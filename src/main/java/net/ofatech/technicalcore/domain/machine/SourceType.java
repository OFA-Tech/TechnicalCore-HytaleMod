package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.energy.HeatLoad;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.rotation.Engine;
import net.ofatech.technicalcore.domain.rotation.FuelEngine;
import net.ofatech.technicalcore.domain.rule.SourceRule;

/**
 * A block that makes power: electricity, or rotation for a shaft. It burns fuel unless it has a
 * {@link #rule} or is {@link #turnedByHand}.
 */
public final class SourceType {

    /** Force and top speed are 0 unless it turns a shaft, and the temperature unless it gives heat. */
    private record Values(
            String kind,
            long capacity,
            long watts,
            long force,
            int topSpeed,
            int pressMillis,
            SourceRule rule,
            int celsius,
            boolean burns,
            Set<String> fuelItems,
            long fuelTank,
            int speed) {}

    private final Values values;

    private SourceType(Values values) {
        Guard.notBlank(values.kind, "kind");
        Guard.inRange(values.watts, 1, Cable.MAX, "watts");
        Guard.inRange(values.capacity, 1, values.force > 0 ? Engine.MAX_FORCE : Cable.MAX, "capacity");
        if (values.capacity * 1_000 < values.watts) {
            throw new DomainException("A buffer of " + values.capacity + " J is too small for " + values.watts + " W");
        }
        if (values.fuelTank > 0 && (values.rule != null || values.pressMillis > 0)) {
            throw new DomainException("Only a source that burns Hytale's fuel has a fuel tank");
        }
        if (values.speed > 1 && (values.rule != null || values.pressMillis > 0 || values.force > 0)) {
            throw new DomainException("Only a source that burns Hytale's fuel and turns no shaft can be faster");
        }
        this.values = values;
    }

    /**
     * @param kind id of the kind of power; for {@link PowerKind#ROTATION} use {@link #turning}
     * @param watts the most power it makes
     */
    public static SourceType of(String kind, long watts) {
        if (PowerKind.ROTATION.equals(kind)) {
            throw new DomainException("A source that turns a shaft needs a force and a top speed");
        }
        if (PowerKind.HEAT.equals(kind)) {
            throw new DomainException("A source of heat needs a temperature");
        }
        return new SourceType(new Values(kind, Math.max(1_000, watts), watts, 0, 0, 0, null, 0, false, Set.of(), 0, 1));
    }

    /**
     * @param watts the most heat it makes
     * @param celsius it gives only while its line is colder than this
     */
    public static SourceType heating(long watts, int celsius) {
        Guard.inRange(celsius, HeatLoad.AIR + 1, 100_000, "celsius");
        return new SourceType(new Values(
                PowerKind.HEAT, Math.max(1_000, watts), watts, 0, 0, 0, null, celsius, false, Set.of(), 0, 1));
    }

    /**
     * @param force joules per turn it gives
     * @param topSpeed turns per minute; above this it gives nothing
     */
    public static SourceType turning(long force, int topSpeed) {
        long watts = FuelEngine.watts(new Engine(1, force, topSpeed));
        long capacity = Math.min(Engine.MAX_FORCE, Math.max(1_000, watts));
        return new SourceType(
                new Values(PowerKind.ROTATION, capacity, watts, force, topSpeed, 0, null, 0, false, Set.of(), 0, 1));
    }

    /**
     * A source that turns a shaft while players press it. It has no buffer.
     *
     * @param pressMillis how long it turns after a press. Pressing again before that starts the time again, so pressing
     *     faster gives no more.
     */
    public static SourceType turnedByHand(long force, int topSpeed, int pressMillis) {
        Guard.inRange(pressMillis, 1, 60_000, "pressMillis");
        Values turning = turning(force, topSpeed).values;
        return new SourceType(new Values(
                turning.kind,
                turning.capacity,
                turning.watts,
                force,
                topSpeed,
                pressMillis,
                null,
                0,
                false,
                Set.of(),
                0,
                1));
    }

    /**
     * @param joules what its buffer holds instead of one second of its power. One that turns a shaft starts when the
     *     buffer is full.
     */
    public SourceType capacity(long joules) {
        return new SourceType(new Values(
                values.kind,
                joules,
                values.watts,
                values.force,
                values.topSpeed,
                values.pressMillis,
                values.rule,
                values.celsius,
                values.burns,
                values.fuelItems,
                values.fuelTank,
                values.speed));
    }

    /**
     * Gives it a tank that pipes fill with liquid fuels: every liquid ScienceCore knows a heating value by volume of.
     * The tank burns before the fuel slot. Only for a source without a rule that is not turned by hand.
     */
    public SourceType fuelTank(long millilitres) {
        Guard.inRange(millilitres, 1, TankData.MOST, "millilitres");
        return new SourceType(new Values(
                values.kind,
                values.capacity,
                values.watts,
                values.force,
                values.topSpeed,
                values.pressMillis,
                values.rule,
                values.celsius,
                values.burns,
                values.fuelItems,
                millilitres,
                values.speed));
    }

    /** @return millilitres its fuel tank holds, 0 if it has none */
    public long fuelTank() {
        return values.fuelTank;
    }

    /**
     * Burns its fuel this many times as fast and gives that many times the power, so a fuel still gives the same
     * energy. Its buffer grows with it. Only for a source without a rule that turns no shaft.
     */
    public SourceType faster(int times) {
        Guard.inRange(times, 2, 1_000, "times");
        return new SourceType(new Values(
                values.kind,
                values.capacity * times,
                values.watts * times,
                values.force,
                values.topSpeed,
                values.pressMillis,
                values.rule,
                values.celsius,
                values.burns,
                values.fuelItems,
                values.fuelTank,
                values.speed * times));
    }

    /** @return how many times as fast it burns, 1 for a plain source */
    public int speed() {
        return values.speed;
    }

    /** @param rule decides how much it gives. It burns no fuel then, and one that turns a shaft has no buffer. */
    public SourceType rule(SourceRule rule) {
        return with(rule, false);
    }

    /**
     * Like {@code rule}, but it burns what the rule's {@code nextFuel} names. The share then slows the burning down, so
     * nothing is wasted.
     */
    public SourceType burner(SourceRule rule) {
        return with(rule, true);
    }

    private SourceType with(SourceRule rule, boolean burns) {
        Guard.notNull(rule, "rule");
        if (values.pressMillis > 0) {
            throw new DomainException("A source that is turned by hand cannot have a rule");
        }
        return new SourceType(new Values(
                values.kind,
                values.capacity,
                values.watts,
                values.force,
                values.topSpeed,
                0,
                rule,
                values.celsius,
                burns,
                Set.of(),
                values.fuelTank,
                values.speed));
    }

    /**
     * @param items ids of the items a {@link #burner} burns, so that a pipe brings only those. Without them a pipe
     *     brings it nothing.
     */
    public SourceType fuelItems(String... items) {
        if (!values.burns) {
            throw new DomainException("Only a burner names the items it burns: call burner first");
        }
        Guard.inRange(items.length, 1, 1_000, "items");
        for (String item : items) {
            Guard.notBlank(item, "item");
        }
        return new SourceType(new Values(
                values.kind,
                values.capacity,
                values.watts,
                values.force,
                values.topSpeed,
                values.pressMillis,
                values.rule,
                values.celsius,
                values.burns,
                Set.copyOf(List.of(items)),
                values.fuelTank,
                values.speed));
    }

    /**
     * @param hytaleFuel whether the item is one of the fuels every plain source burns
     * @return whether a pipe may bring it the item
     */
    public boolean takes(String item, BooleanSupplier hytaleFuel) {
        if (values.burns) {
            return values.fuelItems.contains(item);
        }
        return values.rule == null && values.pressMillis == 0 && hytaleFuel.getAsBoolean();
    }

    public Optional<SourceRule> rule() {
        return Optional.ofNullable(values.rule);
    }

    /** @return whether it burns what its rule names, instead of making power from nothing */
    public boolean burns() {
        return values.burns;
    }

    public String kind() {
        return values.kind;
    }

    /** @return for heat: the line temperature up to which it gives */
    public int celsius() {
        return values.celsius;
    }

    public long capacity() {
        return values.capacity;
    }

    public long watts() {
        return values.watts;
    }

    /** @return joules per turn, or 0 if it does not turn a shaft */
    public long force() {
        return values.force;
    }

    /** @return turns per minute, or 0 if it does not turn a shaft */
    public int topSpeed() {
        return values.topSpeed;
    }

    /** @return how long it turns after a press, or 0 if it is not turned by hand */
    public int pressMillis() {
        return values.pressMillis;
    }

    /** @param facing engines of one line that face the same way help each other */
    public Engine engine(Face facing) {
        return new Engine(facing.sign(), values.force, values.topSpeed);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof SourceType type && type.values.equals(values);
    }

    @Override
    public int hashCode() {
        return values.hashCode();
    }

    @Override
    public String toString() {
        return "SourceType" + values;
    }
}
