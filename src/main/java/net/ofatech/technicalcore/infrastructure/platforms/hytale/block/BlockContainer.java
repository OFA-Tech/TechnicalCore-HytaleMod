package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.builtin.crafting.component.ProcessingBenchBlock;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import java.util.Set;
import net.ofatech.technicalcore.application.machine.BlockHost.StockNeighbour;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.machine.BlockKind;

/**
 * A block as a pipe finds it.
 *
 * @param pos where the block keeps its data
 * @param items null if the block is ours and holds none
 * @param own our own part of the block, or null if the block is not ours
 * @param furnace null unless the block is a bench of Hytale's that pipes feed
 */
record BlockContainer(Ref<ChunkStore> block, BlockPos pos, ItemContainer items, OwnBlock own, Furnace furnace) {

    /** How many slots come first for fuel, and how many after those for what is smelted. */
    record Furnace(int fuel, int inputs) {}

    /** The salvage bench stays by hand. */
    private static final Set<String> PIPE_FED = Set.of("Furnace", "Tannery", "Campfire");

    /**
     * Never loads an area. A block in an area that no longer ticks has no live entity, so it is not found either.
     *
     * @return the block, or null if a pipe has no use for it or its loot was not rolled yet
     */
    static BlockContainer find(ChunkGrid grid, BlockPos pos, ComponentType<ChunkStore, OwnBlock> type) {
        BlockSection blocks = section(grid, pos);
        if (blocks == null) {
            return null;
        }
        BlockPos main = mainBlock(pos, blocks.getFiller(pos.x(), pos.y(), pos.z()));
        Ref<ChunkStore> section = grid.getChunkSectionReferenceAtBlock(main.x(), main.y(), main.z());
        if (section == null || !section.isValid()) {
            return null;
        }
        var store = grid.getStore();
        Ref<ChunkStore> block = BlockModule.getBlockEntity(store, section, main.x(), main.y(), main.z());
        if (block == null) {
            return null;
        }
        OwnBlock own = store.getComponent(block, type);
        var container = store.getComponent(block, ItemContainerBlock.getComponentType());
        if (container == null) {
            return own == null ? furnace(store, block, main) : new BlockContainer(block, main, null, own, null);
        }
        return container.getDroplist() != null
                ? null
                : new BlockContainer(block, main, container.getItemContainer(), own, null);
    }

    /** Finds a chest or tank without opening it, rolling loot or reading items before the access check. */
    static StockNeighbour stock(ChunkGrid grid, BlockPos pos, ComponentType<ChunkStore, OwnBlock> type) {
        BlockSection touching = section(grid, pos);
        if (touching == null) {
            return new StockNeighbour(null, false, null);
        }
        BlockPos main = mainBlock(pos, touching.getFiller(pos.x(), pos.y(), pos.z()));
        var section = grid.getChunkSectionReferenceAtBlock(main.x(), main.y(), main.z());
        if (section == null || !section.isValid()) {
            return new StockNeighbour(null, false, null);
        }
        var store = grid.getStore();
        var blocks = store.getComponent(section, BlockSection.getComponentType());
        if (blocks == null) {
            return new StockNeighbour(null, false, null);
        }
        int id = blocks.get(main.x(), main.y(), main.z());
        if (id == BlockType.EMPTY_ID) {
            return null;
        }
        var asset = BlockType.getAssetMap().getAsset(id);
        if (asset == null) {
            return new StockNeighbour(null, false, null);
        }
        var definition = asset.getBlockEntity();
        var ref = BlockModule.getBlockEntity(store, section, main.x(), main.y(), main.z());
        boolean live = ref != null && ref.isValid();
        var own = live ? store.getComponent(ref, type) : definition == null ? null : definition.getComponent(type);
        if (own != null) {
            return own.kind() == BlockKind.TANK ? new StockNeighbour(main, true, null) : null;
        }
        var chestType = ItemContainerBlock.getComponentType();
        var chest = live ? store.getComponent(ref, chestType) : null;
        if (chest != null && chest.getDroplist() == null && chest.getItemContainer() != null) {
            return new StockNeighbour(main, false, () -> count(chest.getItemContainer()));
        }
        return chest != null || definition != null && definition.getComponent(chestType) != null
                ? new StockNeighbour(main, false, null)
                : null;
    }

    static long count(ItemContainer items) {
        long amount = 0;
        for (short slot = 0; slot < items.getCapacity(); slot++) {
            ItemStack stack = items.getItemStack(slot);
            if (!ItemStack.isEmpty(stack)) {
                amount += stack.getQuantity();
            }
        }
        return amount;
    }

    static boolean pipeFed(String bench) {
        return PIPE_FED.contains(bench);
    }

    /** A furnace, tannery or campfire keeps its slots in its bench part, not in a chest's. */
    private static BlockContainer furnace(Store<ChunkStore> store, Ref<ChunkStore> block, BlockPos pos) {
        var bench = store.getComponent(block, ProcessingBenchBlock.getComponentType());
        // Its slots are only there once the game has set the bench up.
        if (bench == null
                || bench.getItemContainer() == null
                || !pipeFed(bench.getBench().getId())) {
            return null;
        }
        var slots = new Furnace(
                bench.getFuelContainer().getCapacity(),
                bench.getInputContainer().getCapacity());
        return new BlockContainer(block, pos, bench.getItemContainer(), null, slots);
    }

    /** A block larger than one cell keeps its data in one of them, and the others say how far away that is. */
    static BlockPos mainBlock(BlockPos pos, int filler) {
        return new BlockPos(
                pos.x() - FillerBlockUtil.unpackX(filler),
                pos.y() - FillerBlockUtil.unpackY(filler),
                pos.z() - FillerBlockUtil.unpackZ(filler));
    }

    /** @return null if the area is not loaded */
    static BlockSection section(ChunkGrid grid, BlockPos pos) {
        Ref<ChunkStore> section = grid.getChunkSectionReferenceAtBlock(pos.x(), pos.y(), pos.z());
        return section == null || !section.isValid()
                ? null
                : grid.getStore().getComponent(section, BlockSection.getComponentType());
    }
}
