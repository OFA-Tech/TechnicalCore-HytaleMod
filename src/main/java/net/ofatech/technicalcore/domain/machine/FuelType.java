package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * An item generators burn although Hytale does not count it as fuel, or for another time than Hytale's.
 *
 * @param item id of the Hytale item
 * @param burnMillis how long one of them burns, in milliseconds
 */
public record FuelType(String item, long burnMillis) {

    public FuelType {
        Guard.notBlank(item, "item");
        Guard.inRange(burnMillis, 1, Cable.MAX, "burnMillis");
    }
}
