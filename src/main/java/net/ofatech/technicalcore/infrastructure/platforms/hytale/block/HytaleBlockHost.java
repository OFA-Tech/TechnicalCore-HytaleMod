package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.builtin.crafting.CraftingPlugin;
import com.hypixel.hytale.builtin.crafting.component.CraftingManager;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.protocol.BenchType;
import com.hypixel.hytale.protocol.ItemResourceType;
import com.hypixel.hytale.server.core.asset.type.item.config.CraftingRecipe;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.MaterialQuantity;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.machine.BlockHost;
import net.ofatech.technicalcore.application.machine.ItemSlots;
import net.ofatech.technicalcore.domain.machine.FuelType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Recipe;
import net.ofatech.technicalcore.domain.save.SavedData;

/** One of our blocks in the world. Use it only while the block is there, on the world thread. */
final class HytaleBlockHost implements BlockHost<ItemStack> {

    private static final String FUEL = "Fuel";

    private final OwnBlock block;
    private final Ref<ChunkStore> ref;
    private final AddonLists lists;
    private final HytaleItems items;

    HytaleBlockHost(OwnBlock block, Ref<ChunkStore> ref, AddonLists lists, HytaleItems items) {
        this.block = block;
        this.ref = ref;
        this.lists = lists;
        this.items = items;
    }

    @Override
    public void save(SavedData data) {
        block.save(data);
        var info = ref.getStore().getComponent(ref, BlockModule.BlockStateInfo.getComponentType());
        if (info != null) {
            info.markNeedsSaving();
        }
    }

    @Override
    public ItemSlots<ItemStack> slots() {
        ItemContainer container = container();
        int inputs = Math.min(block.inputs(), container.getCapacity());
        return new ItemSlots<>(items, new Contents(container), inputs, container.getCapacity() - inputs);
    }

    /** Takes the recipe with the most ingredients, as Hytale's own furnace does. */
    @Override
    public Recipe<ItemStack> nextRecipe(MachineType type) {
        ItemSlots<ItemStack> slots = slots();
        return CraftingPlugin.getBenchRecipes(BenchType.Processing, type.bench()).stream()
                .filter(recipe -> !recipe.isRestrictedByBenchTierLevel(type.bench(), 1))
                .sorted(Comparator.comparingInt((CraftingRecipe recipe) -> -recipe.getInput().length)
                        .thenComparing(CraftingRecipe::getId))
                .map(recipe -> fill(recipe, slots, type.tier(1).watts()))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    @Override
    public long useFuel() {
        ItemContainer container = container();
        for (short slot = 0; slot < container.getCapacity(); slot++) {
            ItemStack stack = container.getItemStack(slot);
            long burnMillis = ItemStack.isEmpty(stack) ? 0 : burnMillis(stack);
            if (burnMillis > 0) {
                container.setItemStackForSlot(slot, stack.withQuantity(stack.getQuantity() - 1), false);
                return burnMillis;
            }
        }
        return 0;
    }

    private long burnMillis(ItemStack stack) {
        return lists.fuels().all().values().stream()
                .filter(fuel -> fuel.item().equals(stack.getItemId()))
                .map(FuelType::burnMillis)
                .findFirst()
                .orElseGet(() -> isFuel(stack) ? Math.round(stack.getItem().getFuelQuality() * 1_000) : 0);
    }

    /** Every item has a fuel quality, so that alone does not make it fuel. */
    private static boolean isFuel(ItemStack stack) {
        ItemResourceType[] types = stack.getItem().getResourceTypes();
        return types != null && Stream.of(types).anyMatch(type -> FUEL.equals(type.id));
    }

    private static Recipe<ItemStack> fill(CraftingRecipe recipe, ItemSlots<ItemStack> slots, long watts) {
        List<ItemSlots.Need<ItemStack>> needs = Stream.of(recipe.getInput())
                .sorted(Comparator.comparing((MaterialQuantity material) -> material.getItemId() == null))
                .map(HytaleBlockHost::need)
                .toList();
        List<ItemStack> results = CraftingManager.getOutputItemStacks(recipe);
        long joules = Math.max(1, Math.round((double) recipe.getTimeSeconds() * watts));
        return needs.isEmpty() || results.isEmpty()
                ? null
                : slots.pick(needs)
                        .map(ingredients -> new Recipe<>(ingredients, results, joules))
                        .orElse(null);
    }

    /** An exact item must also have the same data, so a charged battery is never used up as a plain one. */
    private static ItemSlots.Need<ItemStack> need(MaterialQuantity material) {
        ItemStack exact = material.toItemStack();
        return new ItemSlots.Need<>(
                stack -> exact == null ? CraftingManager.matches(material, stack) : exact.isEquivalentType(stack),
                material.getQuantity());
    }

    private ItemContainer container() {
        var container = ref.getStore().getComponent(ref, ItemContainerBlock.getComponentType());
        if (container == null) {
            throw new IllegalStateException(block.type() + " has no ItemContainerBlock in its asset file");
        }
        return container.getItemContainer();
    }

    /** The filters are for players, so our own changes skip them. */
    private record Contents(ItemContainer container) implements ItemSlots.Store<ItemStack> {

        @Override
        public ItemStack get(int slot) {
            ItemStack stack = container.getItemStack((short) slot);
            return ItemStack.isEmpty(stack) ? null : stack;
        }

        @Override
        public void set(int slot, ItemStack stack) {
            container.setItemStackForSlot((short) slot, stack, false);
        }
    }
}
