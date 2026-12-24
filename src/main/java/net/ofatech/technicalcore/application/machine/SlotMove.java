package net.ofatech.technicalcore.application.machine;

import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;

/**
 * A player wants to move the items of one slot. The numbers come from the client, so they can be anything.
 *
 * @param target the slot to move to, or {@link #ANYWHERE}
 */
public record SlotMove(Side from, int slot, Side to, int target) {

    /** Any slot with room. */
    public static final int ANYWHERE = -1;

    public enum Side {
        BLOCK,
        BAG
    }

    /**
     * @param inputs how many of the block's slots are inputs; they come first
     * @param blockSlots all slots of the block
     * @param bagSlots all slots of the player
     */
    public Result<Void> check(int inputs, int blockSlots, int bagSlots) {
        int targets = to == Side.BLOCK ? blockSlots : bagSlots;
        if (slot < 0
                || slot >= (from == Side.BLOCK ? blockSlots : bagSlots)
                || target < ANYWHERE
                || target >= targets) {
            return Result.failure(Error.validation("Machine.NoSuchSlot", "This slot does not exist"));
        }
        return to == Side.BLOCK && target >= inputs
                ? Result.failure(Error.forbidden("Machine.OutputOnly", "You can only take items out of this slot"))
                : Result.success();
    }
}
