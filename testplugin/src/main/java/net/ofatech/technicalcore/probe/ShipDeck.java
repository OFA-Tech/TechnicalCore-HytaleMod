package net.ofatech.technicalcore.probe;

import com.hypixel.hytale.common.collection.Flags;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.ChunkColumn;
import com.hypixel.hytale.server.core.universe.world.chunk.ChunkFlag;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockComponentSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;

/**
 * A 5x5 stone floor with a post in one corner and a chest in another. Columns and sections are held loaded:
 * Hytale's unloading works on the main grid's tables whatever grid a chunk belongs to.
 */
final class ShipDeck implements ShipLoader.Parts {

    static final int SIZE = 5;

    @Override
    @SuppressWarnings("deprecation") // Hytale's own generator still adds ChunkColumn
    public void column(Holder<ChunkStore> holder, int x, int z) {
        var column = new WorldChunk(new Flags<ChunkFlag>(), x, z);
        column.addKeepLoaded();
        holder.addComponent(WorldChunk.getComponentType(), column);
        holder.ensureComponent(BlockChunk.getComponentType());
        holder.addComponent(ChunkColumn.getComponentType(), new ChunkColumn());
    }

    @Override
    public void section(Holder<ChunkStore> holder, int x, int y, int z) {
        var section = new ChunkSection(null, x, y, z, false);
        section.addKeepLoaded();
        holder.addComponent(ChunkSection.getComponentType(), section);
        var blocks = holder.ensureAndGetComponent(BlockSection.getComponentType());
        var entities = holder.ensureAndGetComponent(BlockComponentSection.getComponentType());
        if (x != 0 || y != 0 || z != 0) {
            return;
        }
        for (int i = 0; i < SIZE; i++) {
            for (int j = 0; j < SIZE; j++) {
                place(blocks, entities, "Rock_Stone", i, 0, j);
            }
        }
        place(blocks, entities, "Rock_Stone", 0, 1, 0);
        place(blocks, entities, "Rock_Stone", 0, 2, 0);
        place(blocks, entities, "Furniture_Crude_Chest_Small", SIZE - 1, 1, SIZE - 1);
    }

    private static void place(BlockSection blocks, BlockComponentSection entities, String id, int x, int y, int z) {
        int index = BlockType.getAssetMap().getIndex(id);
        var type = BlockType.getAssetMap().getAsset(index);
        blocks.set(x, y, z, index, RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER);
        if (type.getBlockEntity() != null) {
            entities.addBlockHolder(
                    ChunkUtil.indexBlock(x, y, z), type.getBlockEntity().clone());
        }
    }
}
