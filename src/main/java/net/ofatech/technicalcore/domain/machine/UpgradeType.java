package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import java.util.Objects;
import net.ofatech.technicalcore.domain.guard.Guard;

/** An item that improves the machine it is put into. */
public final class UpgradeType {
    private final String item;
    private final int speedPercent;

    private UpgradeType(String item, int speedPercent) {
        Guard.notBlank(item, "item");
        Guard.inRange(speedPercent, 1, 1_000, "speedPercent");
        this.item = item;
        this.speedPercent = speedPercent;
    }

    /**
     * @param item id of the Hytale item
     * @param speedPercent how much faster the machine works, for example 50. It uses that much more power too.
     */
    public static UpgradeType of(String item, int speedPercent) {
        return new UpgradeType(item, speedPercent);
    }

    public String item() {
        return item;
    }

    public int speedPercent() {
        return speedPercent;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof UpgradeType type && type.item.equals(item) && type.speedPercent == speedPercent;
    }

    @Override
    public int hashCode() {
        return Objects.hash(item, speedPercent);
    }

    @Override
    public String toString() {
        return "UpgradeType" + List.of(item, speedPercent);
    }
}
