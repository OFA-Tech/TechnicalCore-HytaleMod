package net.ofatech.technicalcore.domain.rotation;

import java.util.Optional;
import net.ofatech.technicalcore.domain.energy.HeatLoad;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.rule.ConverterRule;

/** A block that turns one kind of power into another: rotation and electricity, or electricity into heat. */
public final class ConverterType {

    private static final int KEPT = 900;

    private record Values(
            long capacity,
            long force,
            int topSpeed,
            int kept,
            ConverterRule rule,
            long heatWatts,
            int celsius,
            String liquid,
            String gas,
            long liquidAmount,
            long gasAmount) {

        private Values with(int newKept, ConverterRule newRule) {
            return new Values(
                    capacity,
                    force,
                    topSpeed,
                    newKept,
                    newRule,
                    heatWatts,
                    celsius,
                    liquid,
                    gas,
                    liquidAmount,
                    gasAmount);
        }
    }

    private final Values values;

    private ConverterType(Values values) {
        Guard.inRange(values.capacity, 1, Engine.MAX_FORCE, "capacity");
        Guard.inRange(values.kept, 1, 1_000, "kept");
        if (values.celsius == 0) {
            new Engine(1, values.force, values.topSpeed);
        }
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
        return new ConverterType(new Values(capacity, force, topSpeed, KEPT, null, 0, 0, null, null, 0, 0));
    }

    /**
     * An electric heater: it takes electricity and warms a line of heat, keeping all of it. Its buffer holds half a second
     * of its power.
     *
     * @param watts the power it takes at most
     * @param celsius it gives heat only while the line is colder than this
     */
    public static ConverterType heating(long watts, int celsius) {
        Guard.inRange(watts, 1, Engine.MAX_FORCE, "watts");
        Guard.inRange(celsius, HeatLoad.AIR + 1, 100_000, "celsius");
        return new ConverterType(
                new Values(Math.max(1_000, watts / 2), 0, 0, 1_000, null, watts, celsius, null, null, 0, 0));
    }

    /**
     * A boiler: it takes heat from a line and turns one unit of a liquid into one unit of a gas that carries energy. It
     * keeps all of the heat unless {@link #kept} says otherwise.
     *
     * @param liquid content id of what it boils
     * @param gas content id of what it makes; its energy value comes from the content energy list
     * @param watts the heat it takes at most
     * @param celsius it works only while the line is hotter than this
     * @param liquidAmount how much liquid it holds
     * @param gasAmount how much gas it holds
     */
    public static ConverterType boiling(
            String liquid, String gas, long watts, int celsius, long liquidAmount, long gasAmount) {
        Guard.notNull(liquid, "liquid");
        Guard.notNull(gas, "gas");
        Guard.inRange(watts, 1, Engine.MAX_FORCE, "watts");
        Guard.inRange(celsius, HeatLoad.AIR + 1, 100_000, "celsius");
        Guard.inRange(liquidAmount, 1, Engine.MAX_FORCE, "liquidAmount");
        Guard.inRange(gasAmount, 1, Engine.MAX_FORCE, "gasAmount");
        return new ConverterType(
                new Values(1, 0, 0, 1_000, null, watts, celsius, liquid, gas, liquidAmount, gasAmount));
    }

    /**
     * An engine that turns a shaft with the energy of a gas, such as a steam engine. It keeps 90% unless {@link #kept}
     * says otherwise.
     *
     * @param gas content id of what drives it
     * @param gasAmount how much of it the engine holds
     */
    public static ConverterType expanding(String gas, long gasAmount, long force, int topSpeed) {
        Guard.notNull(gas, "gas");
        Guard.inRange(gasAmount, 1, Engine.MAX_FORCE, "gasAmount");
        long watts = FuelEngine.watts(new Engine(1, force, topSpeed));
        long buffer = Math.clamp(watts / 2, 1_000, Engine.MAX_FORCE);
        return new ConverterType(new Values(buffer, force, topSpeed, KEPT, null, 0, 0, null, gas, 0, gasAmount));
    }

    /** @param thousandths how much of the energy is left after converting, 1 to 1,000 */
    public ConverterType kept(int thousandths) {
        return new ConverterType(values.with(thousandths, values.rule));
    }

    /** @param rule slows it down */
    public ConverterType rule(ConverterRule rule) {
        Guard.notNull(rule, "rule");
        return new ConverterType(values.with(values.kept, rule));
    }

    /** @return the content id a boiler boils, or null */
    public String liquid() {
        return values.liquid;
    }

    /** @return the content id a boiler makes or an engine runs on, or null */
    public String gas() {
        return values.gas;
    }

    public long liquidAmount() {
        return values.liquidAmount;
    }

    public long gasAmount() {
        return values.gasAmount;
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

    /** @return the temperature it heats up to, or 0 if it makes no heat */
    public int celsius() {
        return values.celsius;
    }

    /** @return the power at its top speed, or what a heater takes */
    public long watts() {
        return values.celsius == 0 ? FuelEngine.watts(new Engine(1, values.force, values.topSpeed)) : values.heatWatts;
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
