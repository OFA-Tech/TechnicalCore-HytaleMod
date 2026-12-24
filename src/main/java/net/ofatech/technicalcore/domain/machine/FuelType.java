package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import java.util.Objects;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.guard.Guard;

/** An item generators burn although Hytale does not count it as fuel, or for another time than Hytale's. */
public final class FuelType {
    private final String item;
    private final long burnMillis;

    private FuelType(String item, long burnMillis) {
        Guard.notBlank(item, "item");
        Guard.inRange(burnMillis, 1, Cable.MAX, "burnMillis");
        this.item = item;
        this.burnMillis = burnMillis;
    }

    /**
     * @param item id of the Hytale item
     * @param burnMillis how long one of them burns, in milliseconds
     */
    public static FuelType of(String item, long burnMillis) {
        return new FuelType(item, burnMillis);
    }

    public String item() {
        return item;
    }

    public long burnMillis() {
        return burnMillis;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FuelType type && type.item.equals(item) && type.burnMillis == burnMillis;
    }

    @Override
    public int hashCode() {
        return Objects.hash(item, burnMillis);
    }

    @Override
    public String toString() {
        return "FuelType" + List.of(item, burnMillis);
    }
}
