package net.ofatech.technicalcore.domain.ports.game;

import net.ofatech.technicalcore.domain.model.PlayerId;

public interface Messenger {

    void send(PlayerId player, String text);

    void broadcast(String text);
}
