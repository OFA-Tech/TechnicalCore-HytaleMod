package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.AbstractCommand;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import net.ofatech.technicalcore.application.machine.BlockAddress;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.mapping.Messages;

/** {@code /tc-lines}: opens the admin page, or prints the same list on the console. */
final class LinesCommand extends AbstractCommand {

    private static final Error NOT_STOPPED = Error.notFound("Machine.NotStopped", "Nothing is stopped there");

    private final Overview overview;
    private final Predicate<PlayerId> admins;
    private final Log log;

    @SuppressWarnings("this-escape")
    LinesCommand(Overview overview, Predicate<PlayerId> admins, String adminPermission, Log log) {
        super("tc-lines", "technicalcore.ui.linesCommand");
        this.overview = overview;
        this.admins = admins;
        this.log = log;
        requirePermission(adminPermission);
        addSubCommand(new Resume(overview, adminPermission));
    }

    @Override
    protected CompletableFuture<Void> execute(CommandContext context) {
        return overview.problems().thenAccept(entries -> {
            PlayerRef player = context.isPlayer()
                    ? Universe.get().getPlayer(context.sender().getUuid())
                    : null;
            if (player != null) {
                open(player, entries);
                return;
            }
            if (entries.isEmpty()) {
                context.sendMessage(Message.translation("technicalcore.ui.noProblems"));
            }
            entries.forEach(entry -> context.sendMessage(line(entry)));
        });
    }

    private void open(PlayerRef player, List<Overview.Entry> entries) {
        Ref<EntityStore> ref = player.getReference();
        if (ref == null || !ref.isValid()) {
            return;
        }
        Store<EntityStore> store = ref.getStore();
        store.getExternalData().getWorld().execute(() -> {
            Player entity = ref.isValid() ? store.getComponent(ref, Player.getComponentType()) : null;
            if (entity != null) {
                entity.getPageManager()
                        .openCustomPage(ref, store, new LinesPage(player, overview, entries, admins, log));
            }
        });
    }

    static Message line(Overview.Entry entry) {
        return Message.translation("technicalcore.ui.problem")
                .param("type", entry.problem().type())
                .param("place", entry.at().toString())
                .param(
                        "reason",
                        Message.translation(
                                "technicalcore.state." + entry.problem().state()))
                .param("detail", entry.problem().detail());
    }

    /** @return what to tell the admin who asked */
    static Message resumed(boolean done) {
        return done ? Message.translation("technicalcore.ui.resumed") : Messages.error(NOT_STOPPED);
    }

    private static final class Resume extends AbstractCommand {

        private final Overview overview;
        private final RequiredArg<String> id;

        @SuppressWarnings("this-escape")
        Resume(Overview overview, String adminPermission) {
            super("resume", "technicalcore.ui.resumeCommand");
            this.overview = overview;
            requirePermission(adminPermission);
            id = withRequiredArg("id", "technicalcore.ui.resumeId", ArgTypes.GREEDY_STRING);
        }

        @Override
        protected CompletableFuture<Void> execute(CommandContext context) {
            Optional<BlockAddress> at = BlockAddress.parse(context.get(id));
            return at.map(overview::resume)
                    .orElseGet(() -> CompletableFuture.completedFuture(false))
                    .thenAccept(done -> context.sendMessage(resumed(done)));
        }
    }
}
