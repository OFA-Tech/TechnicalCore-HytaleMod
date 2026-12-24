package net.ofatech.technicalcore.domain.model;

import net.ofatech.technicalcore.domain.guard.Guard;

/** A player as seen by our code: identity plus display name. */
public record PlayerInfo(PlayerId id, String name) {

    public PlayerInfo {
        Guard.notNull(id, "id");
        Guard.notBlank(name, "name");
    }
}
