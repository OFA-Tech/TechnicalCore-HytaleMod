package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.server.core.command.system.AbstractCommand;
import java.util.List;
import java.util.function.Predicate;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.system.Log;

/** Every command of the block layer. A test holds each one against the screen table in docs/commands.md. */
final class OwnCommands {

    private OwnCommands() {}

    static List<AbstractCommand> all(Overview overview, Predicate<PlayerId> admins, String adminPermission, Log log) {
        return List.of(new LinesCommand(overview, admins, adminPermission, log));
    }
}
