package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import net.ofatech.technicalcore.application.machine.BlockAddress;
import net.ofatech.technicalcore.application.machine.Readout;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.system.Log;

/** The admin page: lines and machines with a problem, each with a button to resume it. */
final class LinesPage extends InteractiveCustomUIPage<LinesPage.Event> {

    private static final String LAYOUT = "Pages/TechnicalCore/Lines.ui";
    private static final String ROW_LAYOUT = "Pages/TechnicalCore/LineRow.ui";
    /** Enough to work with; the console prints all of them. */
    private static final int MOST_ROWS = 100;

    private final Overview overview;
    private final Predicate<PlayerId> admins;
    private final Log log;
    private List<Overview.Entry> entries;

    LinesPage(PlayerRef player, Overview overview, List<Overview.Entry> entries, Predicate<PlayerId> admins, Log log) {
        super(player, CustomPageLifetime.CanDismiss, Event.CODEC);
        this.overview = overview;
        this.entries = entries;
        this.admins = admins;
        this.log = log;
    }

    @Override
    public void build(
            Ref<EntityStore> ref, UICommandBuilder commands, UIEventBuilder events, Store<EntityStore> store) {
        commands.append(LAYOUT);
        click(events, "#Refresh", "");
        draw(commands, events, Message.raw(""));
    }

    @Override
    public void handleDataEvent(Ref<EntityStore> ref, Store<EntityStore> store, Event event) {
        if (!admins.test(PlayerId.of(playerRef.getUuid()))) {
            close();
            return;
        }
        CompletableFuture<Message> answer = BlockAddress.parse(event.resume)
                .map(at -> overview.resume(at).thenApply(LinesCommand::resumed))
                .orElseGet(() -> CompletableFuture.completedFuture(Message.raw("")));
        answer.thenCompose(info -> overview.problems()
                        .thenAcceptAsync(
                                now -> show(ref, store, now, info),
                                store.getExternalData().getWorld()))
                .exceptionally(error -> {
                    log.error("The list of machine problems could not be updated", error);
                    return null;
                });
    }

    private void show(Ref<EntityStore> ref, Store<EntityStore> store, List<Overview.Entry> now, Message info) {
        Player player = ref.isValid() ? store.getComponent(ref, Player.getComponentType()) : null;
        if (player == null || player.getPageManager().getCustomPage() != this) {
            return;
        }
        entries = now;
        UICommandBuilder commands = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        draw(commands, events, info);
        sendUpdate(commands, events, false);
    }

    private void draw(UICommandBuilder commands, UIEventBuilder events, Message info) {
        commands.set("#Info.TextSpans", info);
        commands.set(
                "#Count.TextSpans",
                entries.isEmpty()
                        ? Message.translation("technicalcore.ui.noProblems")
                        : Message.translation("technicalcore.ui.problemCount").param("count", entries.size()));
        commands.clear("#List");
        for (int i = 0; i < Math.min(entries.size(), MOST_ROWS); i++) {
            Overview.Entry entry = entries.get(i);
            String row = "#List[" + i + "]";
            commands.append("#List", ROW_LAYOUT);
            commands.set(row + " #Text.TextSpans", LinesCommand.line(entry));
            // Only something an error stopped can be resumed; the rest needs a repair.
            boolean stopped = entry.problem().state() == Readout.State.FAILED;
            commands.set(row + " #Resume.Visible", stopped);
            if (stopped) {
                click(events, row + " #Resume", entry.at().toString());
            }
        }
    }

    private static void click(UIEventBuilder events, String button, String resume) {
        events.addEventBinding(CustomUIEventBindingType.Activating, button, EventData.of("Resume", resume), false);
    }

    /** What a click sends back: the address to resume, or nothing to only refresh. */
    static final class Event {

        static final BuilderCodec<Event> CODEC = BuilderCodec.builder(Event.class, Event::new)
                .append(new KeyedCodec<>("Resume", Codec.STRING), (e, v) -> e.resume = v, e -> e.resume)
                .add()
                .build();

        private String resume;
    }
}
