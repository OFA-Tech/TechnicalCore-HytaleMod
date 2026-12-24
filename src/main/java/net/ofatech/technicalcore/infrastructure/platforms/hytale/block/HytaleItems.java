package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import java.util.Map;
import net.ofatech.technicalcore.application.machine.ItemStacks;

final class HytaleItems implements ItemStacks<ItemStack> {

    @Override
    public String id(ItemStack stack) {
        return stack.getItemId();
    }

    @Override
    public String filterId(ItemStack stack) {
        return Buckets.liquidIn(stack.getItemId());
    }

    @Override
    public int count(ItemStack stack) {
        return stack.getQuantity();
    }

    @Override
    public ItemStack withCount(ItemStack stack, int count) {
        return stack.withQuantity(count);
    }

    @Override
    public int maxCount(ItemStack stack) {
        return stack.getItem().getMaxStack();
    }

    @Override
    public boolean same(ItemStack one, ItemStack other) {
        return one.isStackableWith(other);
    }

    @Override
    public Object write(ItemStack stack) {
        return BsonValues.read(ItemStack.CODEC.encode(stack, new ExtraInfo()));
    }

    /** Hytale itself accepts an item whose mod is gone, as an unknown item. */
    @Override
    public ItemStack read(Object saved) {
        ItemStack stack = ItemStack.CODEC.decode(BsonValues.write((Map<?, ?>) saved), new ExtraInfo());
        if (Item.getAssetMap().getAsset(stack.getItemId()) == null) {
            throw new IllegalArgumentException("Unknown item " + stack.getItemId());
        }
        return stack;
    }
}
