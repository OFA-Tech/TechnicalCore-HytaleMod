package net.ofatech.technicalcore.domain.ports.command;

import net.ofatech.technicalcore.domain.guard.Guard;

public record ArgSpec(String name, String description, ArgType type, boolean required) {

    public ArgSpec {
        Guard.notBlank(name, "name");
        Guard.notNull(description, "description");
        Guard.notNull(type, "type");
    }
}
