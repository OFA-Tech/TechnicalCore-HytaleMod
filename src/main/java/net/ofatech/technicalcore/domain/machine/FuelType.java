package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import java.util.Objects;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.guard.Guard;

/** An item generators burn although Hytale does not count it as fuel, or for another time than Hytale's. */
public final class FuelType {
    private final ItemMatch what;
    private final long burnMillis;

    private FuelType(ItemMatch what, long burnMillis) {
        Guard.notNull(what, "what");
        Guard.inRange(burnMillis, 1, Cable.MAX, "burnMillis");
        this.what = what;
        this.burnMillis = burnMillis;
    }

    /**
     * @param item id of the Hytale item
     * @param burnMillis how long one of them burns, in milliseconds
     */
    public static FuelType of(String item, long burnMillis) {
        return of(ItemMatch.item(item), burnMillis);
    }

    public static FuelType of(ItemMatch what, long burnMillis) {
        return new FuelType(what, burnMillis);
    }

    public ItemMatch what() {
        return what;
    }

    public long burnMillis() {
        return burnMillis;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FuelType type && type.what.equals(what) && type.burnMillis == burnMillis;
    }

    @Override
    public int hashCode() {
        return Objects.hash(what, burnMillis);
    }

    @Override
    public String toString() {
        return "FuelType" + List.of(what, burnMillis);
    }
}
