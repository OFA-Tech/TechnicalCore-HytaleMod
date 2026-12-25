package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.structure.Ground;
import net.ofatech.technicalcore.domain.structure.Site;

/**
 * Reads the places of a structure. Call it on the world's thread.
 *
 * <p>shortcut: claims are kept for places in the world, so on a grid that moves a structure stays "can't tell". Settle
 * it with the moving-block engine.
 */
final class HytaleGround implements Ground {

    private final ChunkGrid grid;

    HytaleGround(ChunkGrid grid) {
        this.grid = grid;
    }

    @Override
    public Site.Cell cell(BlockPos at) {
        return HytaleBlockChanger.cell(grid, at);
    }

    @Override
    public long changes(BlockPos at) {
        var section = BlockContainer.section(grid, at);
        return section == null ? 0 : section.getLocalChangeCounter();
    }

    @Override
    public Site.Land land(PlayerId owner, BlockPos at) {
        if (!grid.isMainChunkGrid()) {
            return Site.Land.UNKNOWN;
        }
        try {
            return HytaleBlockChanger.land(
                    ControlCoreApi.get().claims(), owner, grid.getWorld().getName(), at.x(), at.z());
        } catch (RuntimeException | LinkageError e) {
            return Site.Land.UNKNOWN;
        }
    }
}
