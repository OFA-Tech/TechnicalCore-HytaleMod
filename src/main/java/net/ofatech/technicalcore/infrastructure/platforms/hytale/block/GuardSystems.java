package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.component.Archetype;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ResourceType;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.component.system.WorldEventSystem;
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.DamageBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.UseBlockEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.game.Permissions;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.mapping.Messages;
import org.joml.Vector3i;

/** Keeps private blocks from being broken by others, and learns who places a block. */
final class GuardSystems {

    private GuardSystems() {}

    static Result<Void> allowed(Access access, PlayerId player, Permissions permissions, String adminPermission) {
        return access.breakBlock(player, player != null && permissions.has(player, adminPermission));
    }

    /** @param tell only for a player who was refused */
    static boolean refuses(Result<Void> allowed, PlayerId player, BiConsumer<PlayerId, Error> tell) {
        if (allowed.isFailure() && player != null) {
            tell.accept(player, allowed.error());
        }
        return allowed.isFailure();
    }

    /** A refused placer is not learnt, or a stranger would own what stands there. */
    static void placing(boolean refused, PlayerId player, Runnable cancel, Consumer<PlayerId> learn) {
        if (refused) {
            cancel.run();
        } else if (player != null) {
            learn.accept(player);
        }
    }

    /** Asks the rule of the block itself. */
    record Guard(ResourceType<ChunkStore, WorldBlocks> worldBlocks, Permissions permissions, String adminPermission) {

        /** @param player who does it, or null if it is no player */
        boolean refuses(Store<EntityStore> store, ChunkGrid grid, Vector3i at, PlayerId player) {
            Result<Void> allowed =
                    allowed(grid(store, grid).blocks().access(position(at)), player, permissions, adminPermission);
            return GuardSystems.refuses(allowed, player, Guard::tell);
        }

        private static void tell(PlayerId player, Error why) {
            PlayerRef ref = Universe.get().getPlayer(player.value());
            if (ref != null) {
                ref.sendMessage(Messages.error(why));
            }
        }

        WorldBlocks.Grid grid(Store<EntityStore> store, ChunkGrid grid) {
            return store.getExternalData()
                    .getWorld()
                    .getChunkStore()
                    .getStore()
                    .getResource(worldBlocks)
                    .grid(grid);
        }
    }

    static final class Breaking extends EntityEventSystem<EntityStore, BreakBlockEvent> {

        private final Guard guard;

        Breaking(Guard guard) {
            super(BreakBlockEvent.class);
            this.guard = guard;
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Archetype.empty();
        }

        @Override
        public void handle(
                int index,
                ArchetypeChunk<EntityStore> chunk,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> buffer,
                BreakBlockEvent event) {
            if (guard.refuses(store, event.getChunkGrid(), event.getTargetBlock(), player(chunk, index))) {
                event.setCancelled(true);
            }
        }
    }

    /**
     * Refusing the break alone is not enough: Hytale still drops what the block's file sets for the tool, and a tool that
     * changes the state of the block never asks to break it.
     */
    static final class Damaging extends EntityEventSystem<EntityStore, DamageBlockEvent> {

        private final Guard guard;

        Damaging(Guard guard) {
            super(DamageBlockEvent.class);
            this.guard = guard;
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Archetype.empty();
        }

        @Override
        public void handle(
                int index,
                ArchetypeChunk<EntityStore> chunk,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> buffer,
                DamageBlockEvent event) {
            if (guard.refuses(store, event.getChunkGrid(), event.getTargetBlock(), player(chunk, index))) {
                event.setCancelled(true);
            }
        }
    }

    /** Damage that nobody caused, such as some explosions. The break that follows it cannot be refused. */
    static final class DamagingByNobody extends WorldEventSystem<EntityStore, DamageBlockEvent> {

        private final Guard guard;

        DamagingByNobody(Guard guard) {
            super(DamageBlockEvent.class);
            this.guard = guard;
        }

        @Override
        public void handle(Store<EntityStore> store, CommandBuffer<EntityStore> buffer, DamageBlockEvent event) {
            if (guard.refuses(store, event.getChunkGrid(), event.getTargetBlock(), null)) {
                event.setCancelled(true);
            }
        }
    }

    /** Placing over a private block would remove it, so that is refused too. */
    static final class Placing extends EntityEventSystem<EntityStore, PlaceBlockEvent> {

        private final Guard guard;

        Placing(Guard guard) {
            super(PlaceBlockEvent.class);
            this.guard = guard;
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Archetype.empty();
        }

        @Override
        public void handle(
                int index,
                ArchetypeChunk<EntityStore> chunk,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> buffer,
                PlaceBlockEvent event) {
            PlayerId player = player(chunk, index);
            GuardSystems.placing(
                    guard.refuses(store, event.getChunkGrid(), event.getTargetBlock(), player),
                    player,
                    () -> event.setCancelled(true),
                    placer ->
                            guard.grid(store, event.getChunkGrid()).placing(position(event.getTargetBlock()), placer));
        }
    }

    /** A private switch is flipped and opened only by its owner. */
    static final class Using extends EntityEventSystem<EntityStore, UseBlockEvent.Pre> {
        private final Guard guard;

        Using(Guard guard) {
            super(UseBlockEvent.Pre.class);
            this.guard = guard;
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Archetype.empty();
        }

        @Override
        public void handle(
                int index,
                ArchetypeChunk<EntityStore> chunk,
                Store<EntityStore> store,
                CommandBuffer<EntityStore> buffer,
                UseBlockEvent.Pre event) {
            var at = position(event.getTargetBlock());
            if (!guard.grid(store, event.getChunkGrid()).blocks().mayUse(at, player(chunk, index))) {
                event.setCancelled(true);
            }
        }
    }

    private static PlayerId player(ArchetypeChunk<EntityStore> chunk, int index) {
        PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
        return player == null ? null : PlayerId.of(player.getUuid());
    }

    private static BlockPos position(Vector3i at) {
        return new BlockPos(at.x, at.y, at.z);
    }
}
