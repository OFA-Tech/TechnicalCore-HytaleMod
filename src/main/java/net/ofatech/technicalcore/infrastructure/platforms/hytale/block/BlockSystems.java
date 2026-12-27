package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.ResourceType;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.component.system.EntityHolderEventSystem;
import com.hypixel.hytale.component.system.HierarchyScope;
import com.hypixel.hytale.component.system.RefSystem;
import com.hypixel.hytale.component.system.tick.TickingSystem;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.block.BlockReplaceEvent;
import com.hypixel.hytale.server.core.modules.entity.item.ItemComponent;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockComponentSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.events.ecs.SectionUnloadEvent;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import net.ofatech.sciencecore.api.MaterialsApi;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.machine.PlacedBlocks;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.block.WorldBlocks.Live;
import org.joml.Vector3d;
import org.joml.Vector3i;

/** Connects Hytale's block data to our blocks. All of them also cover grids that move, which Hytale leaves out by default. */
final class BlockSystems {

    private BlockSystems() {}

    /** @return where the top of a block points after this rotation */
    static Face facing(RotationTuple rotation) {
        return facing(rotation, new Vector3i(0, 1, 0));
    }

    private static Face facing(RotationTuple rotation, Vector3i top) {
        rotation.applyRotationTo(top);
        for (Face face : Face.values()) {
            if (face.x() == top.x && face.y() == top.y && face.z() == top.z) {
                return face;
            }
        }
        throw new IllegalStateException("Not a quarter turn: " + rotation);
    }

    /** Notices our blocks when they appear and go, whatever caused it. */
    static final class Presence extends RefSystem<ChunkStore> {

        private final ComponentType<ChunkStore, OwnBlock> type;
        private final ResourceType<ChunkStore, WorldBlocks> worldBlocks;
        private final AddonLists lists;
        private final HytaleItems items;
        private final MaterialsApi materials;
        private final LongSupplier claimChanges;
        private final Log log;
        /** Every block's reader shares it, so a failing claim question is logged once, not once per block. */
        private final AtomicBoolean claimsFailed = new AtomicBoolean();

        Presence(
                ComponentType<ChunkStore, OwnBlock> type,
                ResourceType<ChunkStore, WorldBlocks> worldBlocks,
                AddonLists lists,
                HytaleItems items,
                MaterialsApi materials,
                LongSupplier claimChanges,
                Log log) {
            this.claimChanges = claimChanges;
            this.type = type;
            this.worldBlocks = worldBlocks;
            this.lists = lists;
            this.items = items;
            this.materials = materials;
            this.log = log;
        }

        @Override
        public Query<ChunkStore> getQuery() {
            return Query.and(type, BlockModule.BlockStateInfo.getComponentType());
        }

        @Override
        public HierarchyScope getHierarchyScope() {
            return HierarchyScope.ALL;
        }

        @Override
        public void onEntityAdded(
                Ref<ChunkStore> ref, AddReason reason, Store<ChunkStore> store, CommandBuffer<ChunkStore> buffer) {
            OwnBlock block = buffer.getComponent(ref, type);
            var info = buffer.getComponent(ref, BlockModule.BlockStateInfo.getComponentType());
            Vector3i at = new Vector3i();
            if (!info.fillWorldPos(buffer, at)) {
                return;
            }
            BlockPos pos = new BlockPos(at.x, at.y, at.z);
            if (block.kind() == null || block.type() == null) {
                log.warn("The block at " + pos + " stays off: its asset file sets no Kind or Type");
                return;
            }
            Ref<ChunkStore> section = info.getSectionRef();
            ChunkGrid chunkGrid = ChunkGrid.getParentChunkGrid(buffer, section);
            BlockSection blocks = buffer.getComponent(section, BlockSection.getComponentType());
            if (chunkGrid == null || blocks == null) {
                return;
            }
            WorldBlocks world = buffer.getResource(worldBlocks);
            WorldBlocks.Grid grid = world.grid(chunkGrid);
            BlockType blockType = BlockType.getAssetMap().getAsset(blocks.get(at.x, at.y, at.z));
            grid.blocks()
                    .load(
                            pos,
                            block.kind(),
                            block.type(),
                            block.saved(),
                            block.kind() == BlockKind.BIG_TANK
                                    ? facing(blocks.getRotation(at.x, at.y, at.z), new Vector3i(-1, 0, 0))
                                    : facing(blocks.getRotation(at.x, at.y, at.z)),
                            new HytaleBlockHost(
                                    block,
                                    ref,
                                    chunkGrid,
                                    pos,
                                    type,
                                    new HytaleSurroundings(chunkGrid, pos, materials::ofLiquid),
                                    new HytaleGround(chunkGrid, claimChanges, log, claimsFailed),
                                    lists,
                                    items,
                                    materials,
                                    world.pipeRecipes()));
            world.add(ref, new Live(grid, pos, section, blockType));
            PlayerId player = reason == AddReason.SPAWN ? grid.placedBy(pos) : null;
            if (player != null) {
                grid.blocks().own(pos, player);
            }
        }

        @Override
        public void onEntityRemove(
                Ref<ChunkStore> ref, RemoveReason reason, Store<ChunkStore> store, CommandBuffer<ChunkStore> buffer) {
            Live place = buffer.getResource(worldBlocks).remove(ref);
            if (place == null) {
                return;
            }
            PlacedBlocks<ItemStack> blocks = place.grid().blocks();
            if (reason != RemoveReason.UNLOAD) {
                blocks.remove(place.pos()).ifPresent(removed -> drop(store, place, removed));
                return;
            }
            OwnBlock block = buffer.getComponent(ref, type);
            SavedData data = blocks.unload(place.pos());
            if (!Objects.equals(data, block.saved())) {
                block.save(data);
                buffer.getComponent(ref, BlockModule.BlockStateInfo.getComponentType())
                        .markNeedsSaving(buffer);
            }
        }

        private void drop(Store<ChunkStore> store, Live place, PlacedBlocks.Removed<ItemStack> removed) {
            List<ItemStack> drops = new ArrayList<>(removed.drops());
            Item item = place.blockType() == null ? null : place.blockType().getItem();
            if (item == null) {
                log.warn("The block at " + place.pos() + " has no item, so it drops only what was inside");
            } else {
                ItemStack stack = new ItemStack(item.getId(), 1);
                drops.add(removed.item()
                        .map(data -> withData(stack, place.blockType(), data))
                        .orElse(stack));
            }
            if (drops.isEmpty()) {
                return;
            }
            var world = store.getExternalData().getWorld();
            BlockPos pos = place.pos();
            // The entity store may be in use right now, so this waits its turn, as Hytale's own containers do.
            world.execute(() -> {
                var entities = world.getEntityStore().getStore();
                entities.addEntities(
                        ItemComponent.generateItemDrops(
                                entities,
                                drops,
                                new Vector3d(pos.x() + 0.5, pos.y(), pos.z() + 0.5),
                                Rotation3f.IDENTITY),
                        AddReason.SPAWN);
            });
        }

        /** Hytale replaces all data of the placed block with this, so it starts from the block's normal parts. */
        private ItemStack withData(ItemStack stack, BlockType blockType, SavedData data) {
            Holder<ChunkStore> holder = blockType.getBlockEntity().clone();
            holder.getComponent(type).save(data);
            return stack.withMetadata(ItemStack.Metadata.BLOCK_HOLDER, ChunkStore.REGISTRY.serialize(holder));
        }
    }

    /**
     * Hands the data over when a block takes the place of the same kind of block, such as a cable that changes shape.
     *
     * <p>Only the block where the new one starts hands over. A block larger than one cell, from another mod, can also
     * cover a same block with one of its side cells when it is written by force; that one is removed by Hytale and drops
     * what it holds.
     */
    static final class Replaced extends EntityEventSystem<ChunkStore, BlockReplaceEvent> {

        /** Where the new block starts. The event keeps it in private fields with no getter. */
        private record Start(VarHandle x, VarHandle y, VarHandle z) {

            /** Null when this Hytale version keeps them otherwise: the mod must still start. */
            static Start find(Class<?> event, Log log) {
                try {
                    var lookup = MethodHandles.privateLookupIn(event, MethodHandles.lookup());
                    return new Start(
                            lookup.findVarHandle(event, "baseX", int.class),
                            lookup.findVarHandle(event, "baseY", int.class),
                            lookup.findVarHandle(event, "baseZ", int.class));
                } catch (ReflectiveOperationException e) {
                    log.warn("Cannot read where a new block starts in this Hytale version, so a block larger than one"
                            + " cell takes over every same block it covers: " + e);
                    return null;
                }
            }

            boolean isAt(BlockReplaceEvent event) {
                return event.getSelfX() == (int) x.get(event)
                        && event.getSelfY() == (int) y.get(event)
                        && event.getSelfZ() == (int) z.get(event);
            }
        }

        private final ComponentType<ChunkStore, OwnBlock> type;
        private final ResourceType<ChunkStore, WorldBlocks> worldBlocks;

        private final Start start;

        Replaced(ComponentType<ChunkStore, OwnBlock> type, ResourceType<ChunkStore, WorldBlocks> worldBlocks, Log log) {
            this(type, worldBlocks, log, BlockReplaceEvent.class);
        }

        Replaced(
                ComponentType<ChunkStore, OwnBlock> type,
                ResourceType<ChunkStore, WorldBlocks> worldBlocks,
                Log log,
                Class<?> fields) {
            super(BlockReplaceEvent.class);
            this.type = type;
            this.worldBlocks = worldBlocks;
            this.start = Start.find(fields, log);
        }

        @Override
        public Query<ChunkStore> getQuery() {
            return type;
        }

        @Override
        public HierarchyScope getHierarchyScope() {
            return HierarchyScope.ALL;
        }

        @Override
        public void handle(
                int index,
                ArchetypeChunk<ChunkStore> chunk,
                Store<ChunkStore> store,
                CommandBuffer<ChunkStore> buffer,
                BlockReplaceEvent event) {
            if (start != null && !start.isAt(event)) {
                return;
            }
            Live place = buffer.getResource(worldBlocks).find(chunk.getReferenceTo(index));
            OwnBlock next = event.getNewEntity().getComponent(type);
            if (place == null || next == null) {
                return;
            }
            next.save(place.grid().blocks().replace(place.pos(), next.kind(), next.type(), next.saved()));
        }
    }

    /**
     * The same in an area that is loaded but asleep, where a block is only stored data. Here a covered block is handed
     * over too: Hytale removes it without dropping anything, so its contents would be gone.
     */
    static final class ReplacedStored extends EntityHolderEventSystem<ChunkStore, BlockReplaceEvent> {

        private final ComponentType<ChunkStore, OwnBlock> type;

        ReplacedStored(ComponentType<ChunkStore, OwnBlock> type) {
            super(BlockReplaceEvent.class);
            this.type = type;
        }

        @Override
        public Query<ChunkStore> getQuery() {
            return type;
        }

        @Override
        public void handle(
                Holder<ChunkStore> holder,
                Store<ChunkStore> store,
                CommandBuffer<ChunkStore> buffer,
                BlockReplaceEvent event) {
            OwnBlock old = holder.getComponent(type);
            OwnBlock next = event.getNewEntity().getComponent(type);
            if (next != null && old.kind() == next.kind() && Objects.equals(old.type(), next.type())) {
                boolean fresh = next.saved() == null;
                next.save(PlacedBlocks.carry(next.kind(), old.saved(), next.saved()));
                if (fresh) {
                    old.save(null);
                }
            }
        }
    }

    /**
     * Puts an area with our blocks to sleep before it leaves memory. That writes their data, and Hytale then keeps the
     * area until it is saved. Hytale may call this on several threads at once, so nothing is changed here directly.
     */
    static final class Unloading extends EntityEventSystem<ChunkStore, SectionUnloadEvent> {

        private final ResourceType<ChunkStore, WorldBlocks> worldBlocks;

        Unloading(ResourceType<ChunkStore, WorldBlocks> worldBlocks) {
            super(SectionUnloadEvent.class);
            this.worldBlocks = worldBlocks;
        }

        @Override
        public Query<ChunkStore> getQuery() {
            return BlockComponentSection.getComponentType();
        }

        @Override
        public HierarchyScope getHierarchyScope() {
            return HierarchyScope.ALL;
        }

        @Override
        public void handle(
                int index,
                ArchetypeChunk<ChunkStore> chunk,
                Store<ChunkStore> store,
                CommandBuffer<ChunkStore> buffer,
                SectionUnloadEvent event) {
            Ref<ChunkStore> section = chunk.getReferenceTo(index);
            if (event.isCancelled() || !buffer.getResource(worldBlocks).hasBlocksIn(section)) {
                return;
            }
            event.setResetKeepAlive(false);
            event.setCancelled(true);
            buffer.run(world -> {
                if (section.isValid()) {
                    world.ensureComponent(section, ChunkStore.REGISTRY.getNonTickingComponentType());
                }
            });
        }
    }

    static final class Ticking extends TickingSystem<ChunkStore> {

        private final ResourceType<ChunkStore, WorldBlocks> worldBlocks;

        Ticking(ResourceType<ChunkStore, WorldBlocks> worldBlocks) {
            this.worldBlocks = worldBlocks;
        }

        @Override
        public void tick(float seconds, int systemIndex, Store<ChunkStore> store) {
            store.getResource(worldBlocks).tick(seconds);
        }
    }
}
