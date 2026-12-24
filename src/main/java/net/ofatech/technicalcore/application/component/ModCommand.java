package net.ofatech.technicalcore.application.component;

import net.ofatech.technicalcore.domain.ports.command.CommandContext;
import net.ofatech.technicalcore.domain.ports.command.CommandSpec;
import net.ofatech.technicalcore.domain.ports.command.Reply;
import net.ofatech.technicalcore.domain.result.Result;

/** A chat command. Annotate implementations with {@code @AutoService(ModCommand.class)}. */
public interface ModCommand {

    CommandSpec spec();

    Result<Reply> execute(CommandContext context);
}
