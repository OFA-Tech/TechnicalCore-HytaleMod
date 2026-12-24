package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * A block that stores electricity.
 *
 * @param capacity joules it holds
 * @param watts power it takes or gives
 */
public record BatteryType(long capacity, long watts) {

    public BatteryType {
        Guard.inRange(capacity, 1, Cable.MAX, "capacity");
        Guard.inRange(watts, 1, Cable.MAX, "watts");
    }
}
