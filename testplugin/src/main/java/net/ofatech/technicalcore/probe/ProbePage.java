package net.ofatech.technicalcore.probe;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.ui.ItemGridSlot;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;

/** Check 5: a custom screen with two item slots. Every event it receives is shown to the player as raw text. */
final class ProbePage extends CustomUIPage {

    ProbePage(PlayerRef player) {
        super(player, CustomPageLifetime.CanDismiss);
    }

    @Override
    public void build(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull UICommandBuilder commands,
            @Nonnull UIEventBuilder events,
            @Nonnull Store<EntityStore> store) {
        commands.append("Pages/TCProbePage.ui");
        commands.set(
                "#Slots.Slots", new ItemGridSlot[] {new ItemGridSlot(new ItemStack("TCProbe_Battery")), new ItemGridSlot()
                });
        events.addEventBinding(CustomUIEventBindingType.Dropped, "#Slots", EventData.of("Type", "Dropped"), false);
        events.addEventBinding(
                CustomUIEventBindingType.SlotMouseDragCompleted, "#Slots", EventData.of("Type", "DragCompleted"), false);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, String rawData) {
        playerRef.sendMessage(Message.raw("Screen event: " + rawData));
    }
}
