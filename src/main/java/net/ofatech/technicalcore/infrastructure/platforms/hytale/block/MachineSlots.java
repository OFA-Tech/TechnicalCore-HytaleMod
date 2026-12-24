package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.inventory.container.filter.FilterActionType;
import com.hypixel.hytale.server.core.inventory.container.filter.SlotFilter;
import net.ofatech.technicalcore.application.machine.SlotMove;
import net.ofatech.technicalcore.domain.result.Result;

/**
 * Moves items between a block and a player for our own screen. This is the only part that relies on item slots in a custom
 * screen, see row 3 of {@code docs/in-game-checks.md}.
 */
final class MachineSlots {

    private MachineSlots() {}

    /** Keeps players from putting items into the output slots, also when Hytale swaps two items. */
    private static void protectOutputs(ItemContainer block, int inputs) {
        for (int slot = inputs; slot < block.getCapacity(); slot++) {
            block.setSlotFilter(FilterActionType.ADD, (short) slot, SlotFilter.DENY);
        }
    }

    static Result<Void> move(SlotMove move, ItemContainer block, int inputs, ItemContainer bag) {
        protectOutputs(block, inputs);
        return move.check(inputs, block.getCapacity(), bag.getCapacity()).onSuccess(ok -> {
            ItemContainer from = move.from() == SlotMove.Side.BLOCK ? block : bag;
            ItemContainer to = move.to() == SlotMove.Side.BLOCK ? block : bag;
            ItemStack stack = from.getItemStack((short) move.slot());
            if (ItemStack.isEmpty(stack)) {
                return;
            }
            if (move.target() == SlotMove.ANYWHERE) {
                from.moveItemStackFromSlot((short) move.slot(), to, false, true);
            } else {
                from.moveItemStackFromSlotToSlot(
                        (short) move.slot(), stack.getQuantity(), to, (short) move.target(), true);
            }
        });
    }
}
