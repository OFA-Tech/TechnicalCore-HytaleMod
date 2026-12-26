package net.ofatech.technicalcore.probe;

import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.IChunkLoader;
import com.hypixel.hytale.server.core.universe.world.chunk.heightmap.TreeHeightmap;
import com.hypixel.hytale.function.consumer.TriIntConsumer;
import it.unimi.dsi.fastutil.longs.LongList;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javax.annotation.Nonnull;

/**
 * Gives the probe's grid every column and section, empty ones too: an unanswered one would go on to world
 * generation. Everything handed out is marked never to be saved, because Hytale would write it with the world's
 * saver over the world's own chunk at the same position.
 */
final class ShipLoader implements IChunkLoader.Cubic {

    /** What the probe puts into a column or section that is already marked. */
    interface Parts {
        void column(Holder<ChunkStore> holder, int x, int z);

        void section(Holder<ChunkStore> holder, int x, int y, int z);
    }

    private final Consumer<String> log;
    private final Parts parts;

    ShipLoader(Consumer<String> log, Parts parts) {
        this.log = log;
        this.parts = parts;
    }

    @Nonnull
    @Override
    public CompletableFuture<Holder<ChunkStore>> loadHolder(int x, int z) {
        log.accept("Ship grid asked for column " + x + " " + z);
        var holder = marked();
        parts.column(holder, x, z);
        return CompletableFuture.completedFuture(holder);
    }

    @Override
    public CompletableFuture<Holder<ChunkStore>> loadSectionHolder(int x, int y, int z) {
        var holder = marked();
        parts.section(holder, x, y, z);
        return CompletableFuture.completedFuture(holder);
    }

    private static Holder<ChunkStore> marked() {
        var holder = ChunkStore.REGISTRY.newHolder();
        holder.ensureComponent(ChunkStore.REGISTRY.getNonSerializedComponentType());
        return holder;
    }

    @Nonnull
    @Override
    public LongList getIndexes() {
        return LongList.of();
    }

    @Override
    public void forEachSection(@Nonnull TriIntConsumer consumer) {}

    @Override
    public void forEachSectionY(int x, int z, @Nonnull IntConsumer consumer) {}

    @Override
    public CompletableFuture<Void> resolveTreeHeightmapColumns(
            @Nonnull ChunkGrid grid, int x, int z, TreeHeightmap heightmap) {
        heightmap.abortResolve();
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public void close() {}
}
