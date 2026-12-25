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
import net.ofatech.technicalcore.domain.rule.MachineRule;

/** A machine that turns items into other items with electricity. */
public final class MachineType {
    private final String bench;
    private final List<Tier> tiers;
    private final int upgradeSlots;
    private final List<TankSlot> tanks;
    private final MachineRule rule;
    private final String power;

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
            String bench, List<Tier> tiers, int upgradeSlots, List<TankSlot> tanks, MachineRule rule, String power) {
        this.power = power;
        this.rule = rule;
        Guard.notBlank(bench, "bench");
        tiers = List.copyOf(tiers);
        if (tiers.isEmpty() || !tiers.getFirst().price().isEmpty()) {
            throw new DomainException("A machine needs a first tier, and that one has no price");
        }
        Guard.inRange(upgradeSlots, 0, 100, "upgradeSlots");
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
        return new MachineType(bench, tiers, upgradeSlots, List.of(), null, PowerKind.ELECTRICITY);
    }

    /** @return the same machine with these tanks */
    public MachineType tanks(List<TankSlot> slots) {
        return new MachineType(bench, tiers, upgradeSlots, slots, rule, power);
    }

    /** @return the same machine with its own code */
    public MachineType rule(MachineRule code) {
        Guard.notNull(code, "rule");
        return new MachineType(bench, tiers, upgradeSlots, tanks, code, power);
    }

    /**
     * @param kind electricity or a kind that an addon added. The power of an addon kind pays for items only: what
     *     such a machine pours into its tanks holds no more energy than what it took from them.
     */
    public MachineType power(String kind) {
        Guard.notBlank(kind, "kind");
        if (PowerKind.HEAT.equals(kind) || PowerKind.ROTATION.equals(kind)) {
            throw new DomainException("Machines use electricity or the kinds of addons, not " + kind);
        }
        return new MachineType(bench, tiers, upgradeSlots, tanks, rule, kind);
    }

    public String power() {
        return power;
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
                && type.power.equals(power);
    }

    @Override
    public int hashCode() {
        return Objects.hash(bench, tiers, upgradeSlots, tanks, rule, power);
    }

    @Override
    public String toString() {
        return "MachineType" + List.of(bench, tiers, upgradeSlots, tanks);
    }
}
