package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.builtin.crafting.component.ProcessingBenchBlock;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import net.ofatech.technicalcore.domain.line.BlockPos;

/**
 * A block as a pipe finds it.
 *
 * @param pos where the block keeps its data
 * @param items null if the block is ours and holds none
 * @param own our own part of the block, or null if the block is not ours
 * @param furnace null unless the block is Hytale's furnace
 */
record BlockContainer(Ref<ChunkStore> block, BlockPos pos, ItemContainer items, OwnBlock own, Furnace furnace) {

    /** How many slots come first for fuel, and how many after those for what is smelted. */
    record Furnace(int fuel, int inputs) {}

    /** Other processing benches come later. */
    private static final String FURNACE = "Furnace";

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

    /** A furnace keeps its slots in its bench part, not in a chest's. */
    private static BlockContainer furnace(Store<ChunkStore> store, Ref<ChunkStore> block, BlockPos pos) {
        var bench = store.getComponent(block, ProcessingBenchBlock.getComponentType());
        // Its slots are only there once the game has set the bench up.
        if (bench == null
                || bench.getItemContainer() == null
                || !FURNACE.equals(bench.getBench().getId())) {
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
