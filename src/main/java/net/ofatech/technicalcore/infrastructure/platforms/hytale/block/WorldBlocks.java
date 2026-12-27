package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Resource;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.machine.ChangeLimit;
import net.ofatech.technicalcore.application.machine.PipeRecipes;
import net.ofatech.technicalcore.application.machine.PlacedBlocks;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.event.EventPublisher;
import net.ofatech.technicalcore.domain.ports.system.Log;

/** Our loaded blocks in one world. It is changed only on that world's thread. */
final class WorldBlocks implements Resource<ChunkStore> {

    /** Our blocks on one grid: the world itself, or something that moves. */
    static final class Grid {
        private final ChunkGrid chunks;
        private final PlacedBlocks<ItemStack> blocks;
        private final Map<BlockPos, PlayerId> placing = new HashMap<>();

        private final ShaftVisuals visuals;

        private Grid(ChunkGrid chunks, PlacedBlocks<ItemStack> blocks, ShaftVisuals visuals) {
            this.chunks = chunks;
            this.blocks = blocks;
            this.visuals = visuals;
        }

        ChunkGrid chunks() {
            return chunks;
        }

        PlacedBlocks<ItemStack> blocks() {
            return blocks;
        }

        /** Remembers who is placing a block until the next tick, because the block itself is not told. */
        void placing(BlockPos pos, PlayerId player) {
            placing.put(pos, player);
        }

        /** @return who placed the block, or null */
        PlayerId placedBy(BlockPos pos) {
            return placing.remove(pos);
        }
    }

    /** An open screen that shows one of our blocks. */
    interface Viewer {

        /** @return the block it shows */
        BlockPos pos();

        /** Shows what changed. @return false once the screen is closed */
        boolean refresh();

        void close();
    }

    /** A block that is loaded. Its section can be gone before the block is, so everything is kept here. */
    record Live(Grid grid, BlockPos pos, Ref<ChunkStore> section, BlockType blockType) {}

    private final AddonLists lists;
    private final HytaleItems items;
    private final EventPublisher events;
    private final Log log;
    private final PipeRecipes.Kept<ItemStack> pipeRecipes = new PipeRecipes.Kept<>();
    private final Map<ChunkGrid, Grid> grids = new IdentityHashMap<>();
    private final Map<Ref<ChunkStore>, Live> live = new IdentityHashMap<>();
    private final List<Viewer> viewers = new ArrayList<>();
    private double millis;
    private double sinceRefresh;

    private final ChangeLimit limit;
    private boolean changesFailed;
    /** Items of drops we could not give, each logged once. */
    private final Set<String> unknownDrops = ConcurrentHashMap.newKeySet();

    WorldBlocks(AddonLists lists, HytaleItems items, EventPublisher events, Log log, ChangeLimit limit) {
        this.limit = limit;
        this.lists = lists;
        this.items = items;
        this.events = events;
        this.log = log;
    }

    PipeRecipes.Kept<ItemStack> pipeRecipes() {
        return pipeRecipes;
    }

    Grid grid(ChunkGrid grid) {
        return grids.computeIfAbsent(
                grid,
                key -> new Grid(
                        key,
                        new PlacedBlocks<>(
                                key.getWorld().getName(),
                                idOf(key),
                                lists,
                                items,
                                events,
                                log,
                                ControlCoreApi.get().frequencies()),
                        ShaftVisuals.of(key, log)));
    }

    /** @return empty for the world itself */
    private static String idOf(ChunkGrid grid) {
        return grid.isMainChunkGrid() ? "" : String.valueOf(grid.getNetworkId());
    }

    void add(Ref<ChunkStore> block, Live place) {
        live.put(block, place);
    }

    /** @return where the block is, or null if we do not know it */
    Live find(Ref<ChunkStore> block) {
        return live.get(block);
    }

    Live remove(Ref<ChunkStore> block) {
        return live.remove(block);
    }

    /** Only reads, so Hytale's worker threads may ask it while the world thread waits for them. */
    boolean hasBlocksIn(Ref<ChunkStore> section) {
        return live.values().stream().anyMatch(place -> place.section().equals(section));
    }

    void watch(Viewer viewer) {
        viewers.add(viewer);
    }

    /** @return true once every second, because Hytale ignores clicks until the client has answered an update */
    private boolean refreshDue(float seconds) {
        sinceRefresh += seconds;
        if (sinceRefresh < 1) {
            return false;
        }
        sinceRefresh = 0;
        return true;
    }

    /** A screen that fails is closed alone, so the machines and the other screens go on. */
    private boolean isOpen(Viewer viewer) {
        try {
            return viewer.refresh();
        } catch (RuntimeException | LinkageError e) {
            log.error("Closed the screen of the block at " + viewer.pos() + " because it failed", e);
        }
        try {
            viewer.close();
        } catch (RuntimeException | LinkageError e) {
            log.error("The failed screen could not be closed", e);
        }
        return false;
    }

    void tick(float seconds) {
        if (refreshDue(seconds)) {
            // A copy, because closing a screen runs code of the game that may open another one.
            List.copyOf(viewers).stream().filter(viewer -> !isOpen(viewer)).forEach(viewers::remove);
        }
        millis += seconds * 1_000.0;
        int whole = (int) millis;
        millis -= whole;
        pipeRecipes.clear();
        // A copy, because a listener of an event may touch a grid that is new to us.
        for (Grid grid : List.copyOf(grids.values())) {
            grid.placing.clear();
            if (whole > 0) {
                grid.blocks.step(whole);
                grid.visuals.tick(grid.blocks.shafts().lines());
                // Things that move have no claims of their own yet, so their machines change no blocks.
                if (grid.chunks.isMainChunkGrid()) {
                    changeAfterTick(grid);
                }
            }
        }
        grids.keySet().removeIf(ChunkGrid::isDisposed);
    }

    /** Hytale lets no block with a state come or go inside a tick, so the changes are handed over. */
    private void changeAfterTick(Grid grid) {
        if (!grid.blocks.waitingToChange()) {
            return;
        }
        var world = grid.chunks.getWorld();
        world.execute(() -> {
            try {
                var api = ControlCoreApi.get();
                grid.blocks.changeBlocks(
                        new HytaleBlockChanger(world, api.blockChanges(), api.claims(), log, unknownDrops),
                        limit.tick());
            } catch (RuntimeException | LinkageError e) {
                if (!changesFailed) {
                    changesFailed = true;
                    log.error("Breakers and placers cannot work: ControlCore did not answer", e);
                }
            }
        });
    }

    List<Overview.Entry> problems() {
        return grids.values().stream()
                .flatMap(grid -> grid.blocks.problems().stream()
                        .map(problem -> new Overview.Entry(grid.blocks.address(problem.pos()), problem)))
                .toList();
    }

    /** @return whether anything was stopped there */
    boolean resume(BlockAddress at) {
        boolean resumed = false;
        for (Grid grid : grids.values()) {
            resumed |= idOf(grid.chunks).equals(at.grid()) && grid.blocks.resume(at.pos());
        }
        return resumed;
    }

    void saveAll() {
        grids.values().forEach(grid -> grid.blocks.saveAll());
    }

    @Override
    public Resource<ChunkStore> clone() {
        return new WorldBlocks(lists, items, events, log, limit);
    }
}
