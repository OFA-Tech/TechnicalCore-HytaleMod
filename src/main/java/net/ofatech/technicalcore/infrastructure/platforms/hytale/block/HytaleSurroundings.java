package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.hypixel.hytale.server.core.modules.time.WorldTimeResource;
import com.hypixel.hytale.server.core.universe.world.chunk.heightmap.HeightmapColumn;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import java.util.Optional;
import java.util.function.Function;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Surroundings;

/**
 * Reads what is around a block. Call it on the world's thread. On a grid that moves there is no sun, sky or liquid,
 * because its positions are not places in the world. The blocks beside are those of the same grid.
 */
public final class HytaleSurroundings implements Surroundings {

    private final ChunkGrid grid;
    private final BlockPos pos;
    private final Function<String, Optional<String>> materialOf;

    /** @param materialOf the material's id for a Hytale fluid id */
    public HytaleSurroundings(ChunkGrid grid, BlockPos pos, Function<String, Optional<String>> materialOf) {
        this.grid = grid;
        this.pos = pos;
        this.materialOf = materialOf;
    }

    @Override
    public int daylight() {
        if (!grid.isMainChunkGrid()) {
            return 0;
        }
        var time = grid.getWorld().getEntityStore().getStore().getResource(WorldTimeResource.getResourceType());
        return daylight(time.getSunlightFactor());
    }

    @Override
    public boolean openSky() {
        if (!grid.isMainChunkGrid()) {
            return false;
        }
        var column = grid.getChunkReference(ChunkUtil.indexChunkFromBlock(pos.x(), pos.z()));
        if (column == null || !column.isValid()) {
            return false;
        }
        var heights = grid.getStore().getComponent(column, HeightmapColumn.getComponentType());
        return heights != null && openSky(pos.y(), heights.getHeight(pos.x(), pos.z()));
    }

    @Override
    public int height() {
        return pos.y();
    }

    @Override
    public Optional<Liquid> liquid(Face face) {
        if (!grid.isMainChunkGrid()) {
            return Optional.empty();
        }
        int x = pos.x() + face.x();
        int y = pos.y() + face.y();
        int z = pos.z() + face.z();
        var section = grid.getChunkSectionReferenceAtBlock(x, y, z);
        if (section == null || !section.isValid()) {
            return Optional.empty();
        }
        var fluids = grid.getStore().getComponent(section, FluidSection.getComponentType());
        Fluid fluid = fluids == null ? null : fluids.getFluid(x, y, z);
        return fluid == null ? Optional.empty() : liquid(fluid.getId(), materialOf);
    }

    @Override
    public Optional<String> block(Face face) {
        BlockPos beside = new BlockPos(pos.x() + face.x(), pos.y() + face.y(), pos.z() + face.z());
        BlockSection blocks = BlockContainer.section(grid, beside);
        int id = blocks == null ? BlockType.EMPTY_ID : blocks.get(beside.x(), beside.y(), beside.z());
        return id == BlockType.EMPTY_ID
                ? Optional.empty()
                : Optional.ofNullable(BlockType.getAssetMap().getAsset(id)).map(BlockType::getId);
    }

    static int daylight(double factor) {
        return (int) Math.round(Math.clamp(factor, 0.0, 1.0) * 1_000);
    }

    /** @param highest the highest opaque block of the column, which can be the block itself */
    static boolean openSky(int height, int highest) {
        return highest <= height;
    }

    /** Hytale stores no direction, but a source and a finite puddle have names of their own. */
    static Optional<Liquid> liquid(String fluid, Function<String, Optional<String>> materialOf) {
        boolean flowing = !fluid.contains("_Source") && !fluid.contains("_Finite");
        return materialOf.apply(fluid).map(id -> new Liquid(id, flowing));
    }
}
