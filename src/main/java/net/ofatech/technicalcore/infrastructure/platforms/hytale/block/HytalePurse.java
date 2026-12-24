package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.inventory.container.SimpleItemContainer;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.technicalcore.application.machine.ItemSlots;
import net.ofatech.technicalcore.application.machine.MachineActions;

/** The items a player carries. */
record HytalePurse(Store<EntityStore> store, Ref<EntityStore> player, HytaleItems items)
        implements MachineActions.Purse<ItemStack> {

    ItemContainer bag() {
        return InventoryComponent.getCombined(store, player, InventoryComponent.HOTBAR_FIRST);
    }

    @Override
    public Optional<List<ItemStack>> take(Map<String, Integer> wanted) {
        ItemContainer bag = bag();
        var slots = new ItemSlots<>(items, new HytaleBlockHost.Contents(bag), bag.getCapacity(), 0);
        List<ItemSlots.Need<ItemStack>> needs = wanted.entrySet().stream()
                .map(need -> new ItemSlots.Need<ItemStack>(
                        stack -> stack.getItemId().equals(need.getKey()), need.getValue()))
                .toList();
        return slots.pick(needs).filter(slots::take);
    }

    @Override
    public void give(ItemStack stack) {
        SimpleItemContainer.addOrDropItemStack(store, player, bag(), stack);
    }

    @Override
    public void giveNew(String item) {
        give(new ItemStack(item, 1));
    }
}
