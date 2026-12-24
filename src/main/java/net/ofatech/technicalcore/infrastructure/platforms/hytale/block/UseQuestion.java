package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.event.events.ecs.UseBlockEvent;
import com.hypixel.hytale.server.core.modules.interaction.InteractionModule;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import net.ofatech.technicalcore.domain.line.BlockPos;
import org.joml.Vector3i;

/**
 * Asks protection mods whether a player may use a block, with the event Hytale sends before the player opens it. Only
 * the event before the use is sent, so nothing opens. Use it on the world thread.
 */
final class UseQuestion {

    private UseQuestion() {}

    /** An empty place is asked about too, because a chest may be put there later. */
    static boolean mayUse(ChunkGrid grid, BlockPos pos, Ref<EntityStore> player, Store<EntityStore> store) {
        var blocks = BlockContainer.section(grid, pos);
        var manager = store.getComponent(player, InteractionModule.get().getInteractionManagerComponent());
        if (blocks == null || manager == null) {
            return false;
        }
        BlockType block = BlockType.getAssetMap().getAsset(blocks.get(pos.x(), pos.y(), pos.z()));
        if (block == null) {
            return false;
        }
        BlockPos main = BlockContainer.mainBlock(pos, blocks.getFiller(pos.x(), pos.y(), pos.z()));
        var context = InteractionContext.forInteraction(manager, player, InteractionType.Use, store);
        var question = new UseBlockEvent.Pre(
                grid, InteractionType.Use, context, new Vector3i(main.x(), main.y(), main.z()), block);
        store.invoke(player, question);
        return !question.isCancelled();
    }
}
