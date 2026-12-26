package net.ofatech.technicalcore.infrastructure.platforms.hytale.medicine;

import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.protocol.InteractionState;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.SimpleItemContainer;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.SimpleInstantInteraction;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import java.util.concurrent.atomic.AtomicReference;
import javax.annotation.Nonnull;
import net.ofatech.technicalcore.application.medicine.Medicine;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.game.Bottle;
import net.ofatech.technicalcore.domain.ports.game.Messenger;

/** The drink itself, at the end of the drinking animation. Next on a treatment, Failed otherwise. */
public final class TreatInteraction extends SimpleInstantInteraction {

    public static final String TYPE = "TechnicalCore_Treat";
    public static final BuilderCodec<TreatInteraction> CODEC = BuilderCodec.builder(
                    TreatInteraction.class, TreatInteraction::new, SimpleInstantInteraction.CODEC)
            .build();

    // The game builds interactions from the asset files, so they cannot be handed these.
    private static final AtomicReference<Setup> SETUP = new AtomicReference<>();

    private record Setup(Medicine medicine, Messenger messenger) {}

    public static void use(Medicine medicine, Messenger messenger) {
        SETUP.set(new Setup(medicine, messenger));
    }

    @Override
    protected void firstRun(
            @Nonnull InteractionType type,
            @Nonnull InteractionContext context,
            @Nonnull CooldownHandler cooldownHandler) {
        context.getState().state = InteractionState.Failed;
        var ref = context.getOwningEntity();
        var commands = context.getCommandBuffer();
        ItemStack held = context.getHeldItem();
        Setup setup = SETUP.get();
        if (setup == null || commands == null || held == null) {
            return;
        }
        PlayerRef player = commands.getComponent(ref, PlayerRef.getComponentType());
        if (player == null) {
            return;
        }
        PlayerId id = new PlayerId(player.getUuid());
        Medicine.Outcome outcome = setup.medicine().drink(id, new Bottle() {
            @Override
            public boolean take() {
                var taken = context.getHeldItemContainer().removeItemStackFromSlot(context.getHeldItemSlot(), held, 1);
                if (taken.succeeded()) {
                    context.setHeldItem(taken.getSlotAfter());
                }
                return taken.succeeded();
            }

            @Override
            public void giveBack() {
                SimpleItemContainer.addOrDropItemStack(
                        commands,
                        ref,
                        InventoryComponent.getCombined(commands, ref, InventoryComponent.HOTBAR_STORAGE_BACKPACK),
                        held.withQuantity(1));
            }
        });
        if (outcome == Medicine.Outcome.TREATED) {
            context.getState().state = InteractionState.Finished;
        } else if (outcome == Medicine.Outcome.NOTHING_TO_TREAT) {
            setup.messenger().send(id, "technicalcore.medicine.nothing");
        }
    }
}
