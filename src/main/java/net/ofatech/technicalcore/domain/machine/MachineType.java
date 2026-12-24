package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * A machine that turns items into other items with electricity.
 *
 * @param bench id of the Hytale bench whose recipes it makes, for example {@code Furnace}
 * @param tiers what each tier can do, the first one free
 * @param upgradeSlots how many upgrades fit in it
 */
public record MachineType(String bench, List<Tier> tiers, int upgradeSlots) {

    /**
     * @param capacity joules its own buffer holds
     * @param watts power it works with
     * @param price how many of which item the step up to this tier costs, by item id
     */
    public record Tier(long capacity, long watts, Map<String, Integer> price) {

        public Tier {
            Guard.inRange(capacity, 1, Cable.MAX, "capacity");
            Guard.inRange(watts, 1, Cable.MAX, "watts");
            price = Map.copyOf(price);
            price.forEach((item, count) -> Guard.inRange(count, 1, Integer.MAX_VALUE, "price of " + item));
        }
    }

    public MachineType {
        Guard.notBlank(bench, "bench");
        tiers = List.copyOf(tiers);
        if (tiers.isEmpty() || !tiers.getFirst().price().isEmpty()) {
            throw new DomainException("A machine needs a first tier, and that one has no price");
        }
        Guard.inRange(upgradeSlots, 0, 100, "upgradeSlots");
    }

    /** @param number from 1. A saved tier the machine no longer has counts as the highest one. */
    public Tier tier(int number) {
        return tiers.get(Math.min(number, tiers.size()) - 1);
    }

    /** @return the tier after this one, or empty if it is the highest */
    public Optional<Tier> next(int number) {
        return number < tiers.size() ? Optional.of(tiers.get(number)) : Optional.empty();
    }
}
