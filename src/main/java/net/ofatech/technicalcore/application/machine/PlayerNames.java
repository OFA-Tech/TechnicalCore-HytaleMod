package net.ofatech.technicalcore.application.machine;

import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.model.PlayerInfo;
import net.ofatech.technicalcore.domain.ports.game.PlayerData;
import net.ofatech.technicalcore.domain.ports.game.Players;

/** The names behind the ids on a trusted list, kept so that somebody who is away is still shown by name. */
public record PlayerNames(Players players, PlayerData data) {

    private static final String KEY = "name";

    /** @return whether the player is online, and so their name is now kept */
    boolean remember(PlayerId id) {
        var online = players.find(id);
        online.ifPresent(player -> data.put(id, KEY, player.name()));
        return online.isPresent();
    }

    /** @return the name, or the id if this server never saw one */
    public String name(PlayerId id) {
        return players.find(id)
                .map(PlayerInfo::name)
                .or(() -> data.get(id, KEY))
                .orElseGet(id::toString);
    }
}
