package net.ofatech.technicalcore.domain.pipe;

import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * A block that moves things between the blocks beside its line.
 *
 * @param itemsPerSecond how many items each pulling face moves
 * @param litresPerSecond how many litres of a liquid each pulling face moves
 */
public record PipeType(int itemsPerSecond, int litresPerSecond) {

    int perSecond(Cargo cargo) {
        return cargo == Cargo.ITEMS ? itemsPerSecond : litresPerSecond;
    }

    public PipeType {
        Guard.inRange(itemsPerSecond, 1, Integer.MAX_VALUE, "itemsPerSecond");
        Guard.inRange(litresPerSecond, 1, Integer.MAX_VALUE, "litresPerSecond");
    }
}
