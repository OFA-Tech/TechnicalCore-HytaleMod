package net.ofatech.technicalcore.domain.pipe;

import java.util.List;
import java.util.Objects;
import net.ofatech.technicalcore.domain.guard.Guard;

/** A block that moves things between the blocks beside its line. */
public final class PipeType {
    private final int itemsPerSecond;
    private final int litresPerSecond;

    private PipeType(int itemsPerSecond, int litresPerSecond) {
        Guard.inRange(itemsPerSecond, 1, Integer.MAX_VALUE, "itemsPerSecond");
        Guard.inRange(litresPerSecond, 1, Integer.MAX_VALUE, "litresPerSecond");
        this.itemsPerSecond = itemsPerSecond;
        this.litresPerSecond = litresPerSecond;
    }

    /**
     * @param itemsPerSecond how many items each pulling face moves
     * @param litresPerSecond how many litres of a liquid each pulling face moves
     */
    public static PipeType of(int itemsPerSecond, int litresPerSecond) {
        return new PipeType(itemsPerSecond, litresPerSecond);
    }

    public int itemsPerSecond() {
        return itemsPerSecond;
    }

    public int litresPerSecond() {
        return litresPerSecond;
    }

    int perSecond(Cargo cargo) {
        return cargo == Cargo.ITEMS ? itemsPerSecond : litresPerSecond;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PipeType type
                && type.itemsPerSecond == itemsPerSecond
                && type.litresPerSecond == litresPerSecond;
    }

    @Override
    public int hashCode() {
        return Objects.hash(itemsPerSecond, litresPerSecond);
    }

    @Override
    public String toString() {
        return "PipeType" + List.of(itemsPerSecond, litresPerSecond);
    }
}
