package net.ofatech.technicalcore.domain.ports.command;

import net.ofatech.technicalcore.domain.result.Result;

@FunctionalInterface
public interface CommandHandler {

    Result<Reply> handle(CommandContext context);
}
