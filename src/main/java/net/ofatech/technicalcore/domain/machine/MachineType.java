package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.rotation.Engine;
import net.ofatech.technicalcore.domain.rule.MachineRule;
import net.ofatech.technicalcore.domain.structure.Shape;

/**
 * A machine that turns items into other items with electricity. A machine that asks to be gear-driven can also take its
 * power from a shaft on either end of its axis. It may get both, and together they never give more than one machine's
 * output.
 *
 * <p>Only our crusher ships gear-driven; an addon can ask the same way with {@link #rotation(long)}. What an addon can
 * use, our crusher uses too. The shaft sits on both ends of the block's axis, the same faces an engine of the same
 * facing turns on.
 */
public final class MachineType {
    private final String bench;
    private final List<Tier> tiers;
    private final int upgradeSlots;
    private final List<TankSlot> tanks;
    private final MachineRule rule;
    private final String power;
    private final Shape shape;
    /** Joules per turn a shaft must give to drive this machine directly, 0 when no shaft can. */
    private final long rotationForce;

    /** One tank of a machine: recipes take from an input and fill an output. */
    public record TankSlot(boolean input, String kind, long capacity) {
        public TankSlot {
            Guard.notBlank(kind, "kind");
            Guard.inRange(capacity, 1, TankData.MOST, "capacity");
        }
    }

    public static final class Tier {
        private final long capacity;
        private final long watts;
        private final Map<String, Integer> price;
        /** Upgrades cannot go past it either. */
        public static final int MAX_JOBS = 64;

        private final int jobs;

        private Tier(long capacity, long watts, Map<String, Integer> price, int jobs) {
            Guard.inRange(capacity, 1, Cable.MAX, "capacity");
            Guard.inRange(watts, 1, Cable.MAX, "watts");
            price = Map.copyOf(price);
            price.forEach((item, count) -> Guard.inRange(count, 1, Integer.MAX_VALUE, "price of " + item));
            this.capacity = capacity;
            this.watts = watts;
            Guard.inRange(jobs, 1, MAX_JOBS, "jobs");
            this.price = price;
            this.jobs = jobs;
        }

        /**
         * @param capacity joules its own buffer holds
         * @param watts power it works with
         * @param price how many of which item the step up to this tier costs, by item id
         */
        public static Tier of(long capacity, long watts, Map<String, Integer> price) {
            return new Tier(capacity, watts, price, 1);
        }

        /** @return the same tier working on this many jobs at once */
        public Tier jobs(int count) {
            return new Tier(capacity, watts, price, count);
        }

        public int jobs() {
            return jobs;
        }

        public long capacity() {
            return capacity;
        }

        public long watts() {
            return watts;
        }

        public Map<String, Integer> price() {
            return price;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Tier type
                    && type.capacity == capacity
                    && type.watts == watts
                    && type.price.equals(price)
                    && type.jobs == jobs;
        }

        @Override
        public int hashCode() {
            return Objects.hash(capacity, watts, price, jobs);
        }

        @Override
        public String toString() {
            return "Tier" + List.of(capacity, watts, price, jobs);
        }
    }

    private MachineType(
            String bench,
            List<Tier> tiers,
            int upgradeSlots,
            List<TankSlot> tanks,
            MachineRule rule,
            String power,
            Shape shape,
            long rotationForce) {
        this.shape = shape;
        this.power = power;
        this.rule = rule;
        this.rotationForce = rotationForce;
        Guard.notBlank(bench, "bench");
        tiers = List.copyOf(tiers);
        if (tiers.isEmpty() || !tiers.getFirst().price().isEmpty()) {
            throw new DomainException("A machine needs a first tier, and that one has no price");
        }
        Guard.inRange(upgradeSlots, 0, 100, "upgradeSlots");
        if (rotationForce < 0) {
            throw new DomainException("Rotation force cannot be negative, not " + rotationForce);
        }
        // A shaft fills the buffer with what it turned, which must not become heat or an addon's power for free.
        if (rotationForce > 0 && !PowerKind.ELECTRICITY.equals(power)) {
            throw new DomainException("Only an electric machine can be driven by a shaft, not " + power);
        }
        this.bench = bench;
        this.tiers = tiers;
        this.upgradeSlots = upgradeSlots;
        this.tanks = List.copyOf(tanks);
        Guard.inRange(tanks.size(), 0, 16, "tanks");
    }

    /**
     * @param bench id of the Hytale bench whose recipes it makes, for example {@code Furnace}
     * @param tiers what each tier can do, the first one free
     * @param upgradeSlots how many upgrades fit in it
     */
    public static MachineType of(String bench, List<Tier> tiers, int upgradeSlots) {
        return new MachineType(bench, tiers, upgradeSlots, List.of(), null, PowerKind.ELECTRICITY, null, 0);
    }

    /** @return the same machine with these tanks */
    public MachineType tanks(List<TankSlot> slots) {
        return new MachineType(bench, tiers, upgradeSlots, slots, rule, power, shape, rotationForce);
    }

    /** @return the same machine with its own code */
    public MachineType rule(MachineRule code) {
        Guard.notNull(code, "rule");
        return new MachineType(bench, tiers, upgradeSlots, tanks, code, power, shape, rotationForce);
    }

    /**
     * @param kind electricity, heat or a kind that an addon added. Heat and the power of an addon kind pay for items: what
     *     such a machine pours into its tanks holds no more energy than what it took from them.
     */
    public MachineType power(String kind) {
        Guard.notBlank(kind, "kind");
        if (PowerKind.ROTATION.equals(kind)) {
            throw new DomainException("Machines use electricity, heat or the kinds of addons, not " + kind);
        }
        return new MachineType(bench, tiers, upgradeSlots, tanks, rule, kind, shape, rotationForce);
    }

    /** A machine of many blocks: it works only while the blocks around it are as the pattern says. */
    public MachineType shape(Shape pattern) {
        Guard.notNull(pattern, "pattern");
        return new MachineType(bench, tiers, upgradeSlots, tanks, rule, power, pattern, rotationForce);
    }

    /**
     * A machine that a shaft can drive, as well as electricity. Both together never give more than one output.
     *
     * @param joulesPerTurn how many joules per turn a shaft must give to carry it, must be more than 0
     * @return the same machine, driven by a shaft on both ends of its axis
     */
    public MachineType rotation(long joulesPerTurn) {
        Guard.inRange(joulesPerTurn, 1, Engine.MAX_FORCE, "joulesPerTurn");
        return new MachineType(bench, tiers, upgradeSlots, tanks, rule, power, shape, joulesPerTurn);
    }

    public Optional<Shape> shape() {
        return Optional.ofNullable(shape);
    }

    public String power() {
        return power;
    }

    /** @return whether a shaft can drive this machine directly, besides electricity */
    public boolean isRotation() {
        return rotationForce > 0;
    }

    /** @return joules per turn a shaft must give to carry this machine, 0 when it runs on electricity */
    public long rotationForce() {
        return rotationForce;
    }

    public Optional<MachineRule> rule() {
        return Optional.ofNullable(rule);
    }

    public List<TankSlot> tanks() {
        return tanks;
    }

    public String bench() {
        return bench;
    }

    public List<Tier> tiers() {
        return tiers;
    }

    public int upgradeSlots() {
        return upgradeSlots;
    }

    /** @param number from 1. A saved tier the machine no longer has counts as the highest one. */
    public Tier tier(int number) {
        return tiers.get(Math.min(number, tiers.size()) - 1);
    }

    /** @return the tier after this one, or empty if it is the highest */
    public Optional<Tier> next(int number) {
        return number < tiers.size() ? Optional.of(tiers.get(number)) : Optional.empty();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof MachineType type
                && type.bench.equals(bench)
                && type.tiers.equals(tiers)
                && type.upgradeSlots == upgradeSlots
                && type.tanks.equals(tanks)
                && Objects.equals(type.rule, rule)
                && type.power.equals(power)
                && Objects.equals(type.shape, shape)
                && type.rotationForce == rotationForce;
    }

    @Override
    public int hashCode() {
        return Objects.hash(bench, tiers, upgradeSlots, tanks, rule, power, shape, rotationForce);
    }

    @Override
    public String toString() {
        return "MachineType" + List.of(bench, tiers, upgradeSlots, tanks, rotationForce);
    }
}
