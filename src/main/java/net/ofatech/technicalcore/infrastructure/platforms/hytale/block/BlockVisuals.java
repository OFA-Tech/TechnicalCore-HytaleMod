package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import net.ofatech.technicalcore.domain.line.BlockPos;

final class BlockVisuals {
    private BlockVisuals() {}

    /** Changes the visual state without replacing the block entity. */
    static void state(ChunkGrid grid, Ref<ChunkStore> section, BlockPos pos, BlockType type, String state) {
        BlockOperations.setBlockInteractionState(grid, section, pos.x(), pos.y(), pos.z(), type, state, false);
    }
}
