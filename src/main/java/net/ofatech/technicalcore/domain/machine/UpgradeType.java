package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * An item that improves the machine it is put into.
 *
 * @param item id of the Hytale item
 * @param speedPercent how much faster the machine works, for example 50. It uses that much more power too.
 */
public record UpgradeType(String item, int speedPercent) {

    public UpgradeType {
        Guard.notBlank(item, "item");
        Guard.inRange(speedPercent, 1, 1_000, "speedPercent");
    }
}
