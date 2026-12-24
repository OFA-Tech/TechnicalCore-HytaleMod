package net.ofatech.technicalcore.probe;

import com.hypixel.hytale.component.Archetype;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.component.system.EntityHolderEventSystem;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.modules.block.BlockReplaceEvent;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockComponentSection;
import com.hypixel.hytale.server.core.universe.world.events.ecs.SectionUnloadEvent;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.function.Predicate;
import javax.annotation.Nonnull;

final class ProbeSystems {

    private ProbeSystems() {}

    /**
     * Adds instead of copying: placing a charged item also fires this event, with the empty new block as the old one,
     * and a copy would wipe the charge that came with the item.
     */
    private static void carryOver(ProbeBlock old, BlockReplaceEvent event) {
        var next = event.getNewEntity().getComponent(ProbeBlock.type);
        if (old != null && next != null) {
            next.add(old);
        }
    }

    /** Check 3: a cable that changes shape hands its data to the new block. */
    static final class Replaced extends EntityEventSystem<ChunkStore, BlockReplaceEvent> {
        Replaced() {
            super(BlockReplaceEvent.class);
        }

        @Override
        public void handle(
                int index,
                @Nonnull ArchetypeChunk<ChunkStore> chunk,
                @Nonnull Store<ChunkStore> store,
                @Nonnull CommandBuffer<ChunkStore> buffer,
                @Nonnull BlockReplaceEvent event) {
            carryOver(chunk.getComponent(index, ProbeBlock.type), event);
        }

        @Override
        public Query<ChunkStore> getQuery() {
            return ProbeBlock.type;
        }
    }

    /** Check 3 in an area that is loaded but not ticking, where the old block is only stored data. */
    static final class ReplacedStored extends EntityHolderEventSystem<ChunkStore, BlockReplaceEvent> {
        ReplacedStored() {
            super(BlockReplaceEvent.class);
        }

        @Override
        public void handle(
                @Nonnull Holder<ChunkStore> holder,
                @Nonnull Store<ChunkStore> store,
                @Nonnull CommandBuffer<ChunkStore> buffer,
                @Nonnull BlockReplaceEvent event) {
            carryOver(holder.getComponent(ProbeBlock.type), event);
        }

        @Override
        public Query<ChunkStore> getQuery() {
            return ProbeBlock.type;
        }
    }

    /**
     * Check 2: writes at the last moment before an area leaves memory. Hytale removes the area right after this
     * event, so the write needs one cancelled unload to be saved; {@link #cancelUnload} compares both ways.
     */
    static final class Unloading extends EntityEventSystem<ChunkStore, SectionUnloadEvent> {
        static volatile boolean cancelUnload = true;

        Unloading() {
            super(SectionUnloadEvent.class);
        }

        @Override
        public void handle(
                int index,
                @Nonnull ArchetypeChunk<ChunkStore> chunk,
                @Nonnull Store<ChunkStore> store,
                @Nonnull CommandBuffer<ChunkStore> buffer,
                @Nonnull SectionUnloadEvent event) {
            var blocks = chunk.getComponent(index, BlockComponentSection.getComponentType());
            boolean wrote = forEachProbe(store, blocks, probe -> {
                if (probe.unloadWritten) {
                    return false;
                }
                probe.unloadWritten = true;
                probe.unloadMark++;
                return true;
            });
            if (wrote && cancelUnload) {
                event.setResetKeepAlive(false);
                event.setCancelled(true);
            }
        }

        @Override
        public Query<ChunkStore> getQuery() {
            return BlockComponentSection.getComponentType();
        }
    }

    /** Runs the change on every probe block of a section, live or stored, and marks the changed ones for saving. */
    static boolean forEachProbe(Store<ChunkStore> store, BlockComponentSection blocks, Predicate<ProbeBlock> change) {
        boolean changed = false;
        for (int i = 0; i < 32 * 32 * 32; i++) {
            var ref = blocks.getBlockReference(i);
            var holder = blocks.getBlockHolder(i);
            ProbeBlock probe = null;
            if (ref != null && ref.isValid()) {
                probe = store.getComponent(ref, ProbeBlock.type);
            } else if (holder != null) {
                probe = holder.getComponent(ProbeBlock.type);
            }
            if (probe != null && change.test(probe)) {
                blocks.markBlockNeedsSaving(i);
                changed = true;
            }
        }
        return changed;
    }

    /** Check 7: stands in for a protection mod. */
    static final class DenyPlace extends EntityEventSystem<EntityStore, PlaceBlockEvent> {
        static volatile boolean deny;

        DenyPlace() {
            super(PlaceBlockEvent.class);
        }

        @Override
        public void handle(
                int index,
                @Nonnull ArchetypeChunk<EntityStore> chunk,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> buffer,
                @Nonnull PlaceBlockEvent event) {
            if (deny) {
                event.setCancelled(true);
            }
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Archetype.empty();
        }
    }
}