package net.ofatech.technicalcore.domain.pipe;

import java.util.List;
import java.util.Objects;
import net.ofatech.technicalcore.domain.guard.Guard;

/** A block that moves things between the blocks beside its line. */
public final class PipeType {
    private final int itemsPerSecond;
    private final int millilitresPerSecond;

    private PipeType(int itemsPerSecond, int millilitresPerSecond) {
        Guard.inRange(itemsPerSecond, 1, Integer.MAX_VALUE, "itemsPerSecond");
        Guard.inRange(millilitresPerSecond, 1, Integer.MAX_VALUE, "millilitresPerSecond");
        this.itemsPerSecond = itemsPerSecond;
        this.millilitresPerSecond = millilitresPerSecond;
    }

    /**
     * @param itemsPerSecond how many items each pulling face moves
     * @param millilitresPerSecond how many millilitres of a liquid each pulling face moves
     */
    public static PipeType of(int itemsPerSecond, int millilitresPerSecond) {
        return new PipeType(itemsPerSecond, millilitresPerSecond);
    }

    public int itemsPerSecond() {
        return itemsPerSecond;
    }

    public int millilitresPerSecond() {
        return millilitresPerSecond;
    }

    int perSecond(Cargo cargo) {
        return cargo == Cargo.ITEMS ? itemsPerSecond : millilitresPerSecond;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PipeType type
                && type.itemsPerSecond == itemsPerSecond
                && type.millilitresPerSecond == millilitresPerSecond;
    }

    @Override
    public int hashCode() {
        return Objects.hash(itemsPerSecond, millilitresPerSecond);
    }

    @Override
    public String toString() {
        return "PipeType" + List.of(itemsPerSecond, millilitresPerSecond);
    }
}
