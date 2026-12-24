package net.ofatech.technicalcore.domain.ports.game;

import net.ofatech.technicalcore.domain.model.PlayerId;

public interface Permissions {

    boolean has(PlayerId player, String node);
}
