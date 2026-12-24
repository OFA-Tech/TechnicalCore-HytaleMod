package net.ofatech.technicalcore.domain.ports.command;

public interface CommandRegistrar {

    void register(CommandSpec spec, CommandHandler handler);
}
