package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import net.ofatech.technicalcore.domain.line.BlockPos;

/**
 * The item container of a block, as a pipe finds it.
 *
 * @param pos where the block keeps its data
 * @param own our own part of the block, or null if the block is not ours
 */
record BlockContainer(Ref<ChunkStore> block, BlockPos pos, ItemContainer items, OwnBlock own) {

    /**
     * Never loads an area. A block in an area that no longer ticks has no live entity, so it is not found either.
     *
     * @return the container, or null if there is none or its loot was not rolled yet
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
        var container = block == null ? null : store.getComponent(block, ItemContainerBlock.getComponentType());
        return container == null || container.getDroplist() != null
                ? null
                : new BlockContainer(block, main, container.getItemContainer(), store.getComponent(block, type));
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
