package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.protocol.BlockFace;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.SimpleBlockInteraction;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import net.ofatech.technicalcore.application.machine.Wrench;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import org.joml.Vector3i;

/** A click with the wrench on a block. The left button copies, the right one pastes or, crouching, turns a face. */
public final class WrenchInteraction extends SimpleBlockInteraction {

    static final String TYPE = "TechnicalCore_Wrench";
    static final BuilderCodec<WrenchInteraction> CODEC = BuilderCodec.builder(
                    WrenchInteraction.class, WrenchInteraction::new, SimpleBlockInteraction.CODEC)
            .append(new KeyedCodec<>("Copy", Codec.BOOLEAN), (i, v) -> i.copy = v, i -> i.copy)
            .add()
            .build();

    /** What a click does once the world's thread is free to change blocks. */
    interface Click {
        void on(World world, PlayerRef player, BlockPos at, Face face, Wrench.Action action);
    }

    // The game builds interactions from the asset files, so they cannot be handed this.
    private static final AtomicReference<Click> CLICK = new AtomicReference<>();

    private boolean copy;

    static void use(Click click) {
        CLICK.set(click);
    }

    @Override
    protected void interactWithBlock(
            @Nonnull World world,
            @Nonnull CommandBuffer<EntityStore> commandBuffer,
            @Nonnull InteractionType type,
            @Nonnull InteractionContext context,
            @Nullable ItemStack itemInHand,
            @Nonnull ChunkGrid chunkGrid,
            @Nonnull Vector3i targetBlock,
            @Nonnull CooldownHandler cooldownHandler) {
        Click click = CLICK.get();
        var ref = context.getOwningEntity();
        PlayerRef player = commandBuffer.getComponent(ref, PlayerRef.getComponentType());
        // Blocks on something that moves are not supported yet.
        if (click == null || player == null || !chunkGrid.isMainChunkGrid()) {
            return;
        }
        var movement = commandBuffer.getComponent(ref, MovementStatesComponent.getComponentType());
        boolean crouching = movement != null && movement.getMovementStates().crouching;
        Wrench.Action action = copy ? Wrench.Action.COPY : crouching ? Wrench.Action.FACE : Wrench.Action.PASTE;
        BlockFace clicked = context.getClientState().blockFace;
        Face face = clicked == null || clicked == BlockFace.None
                ? null
                : Face.valueOf(clicked.name().toUpperCase(Locale.ROOT));
        BlockPos at = new BlockPos(targetBlock.x, targetBlock.y, targetBlock.z);
        world.execute(() -> click.on(world, player, at, face, action));
    }

    @Override
    protected void simulateInteractWithBlock(
            @Nonnull InteractionType type,
            @Nonnull InteractionContext context,
            @Nullable ItemStack itemInHand,
            @Nonnull World world,
            @Nonnull ChunkGrid chunkGrid,
            @Nonnull Vector3i targetBlock) {
        // Only the server changes anything.
    }
}
