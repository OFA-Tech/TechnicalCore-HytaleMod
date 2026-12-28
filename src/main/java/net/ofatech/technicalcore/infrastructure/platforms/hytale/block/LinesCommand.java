package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.AbstractCommand;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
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
            show(player, entries, to -> LinesPage.open(to, overview, entries, admins, log), context::sendMessage);
        });
    }

    /** A player gets the screen; the console, with no player, gets the list. */
    static <P> void show(P player, List<Overview.Entry> entries, Consumer<P> open, Consumer<Message> to) {
        if (player != null) {
            open.accept(player);
            return;
        }
        print(entries, to);
    }

    static void print(List<Overview.Entry> entries, Consumer<Message> to) {
        if (entries.isEmpty()) {
            to.accept(Message.translation("technicalcore.ui.noProblems"));
        }
        entries.forEach(entry -> to.accept(line(entry)));
    }

    static CompletableFuture<Void> resume(
            String id, Function<BlockAddress, CompletableFuture<Boolean>> resume, Consumer<Message> to) {
        return BlockAddress.parse(id)
                .map(resume)
                .orElseGet(() -> CompletableFuture.completedFuture(false))
                .thenAccept(done -> to.accept(resumed(done)));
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
            return LinesCommand.resume(context.get(id), overview::resume, context::sendMessage);
        }
    }
}
