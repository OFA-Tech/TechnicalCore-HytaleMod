package net.ofatech.technicalcore.domain.ports.game;

import net.ofatech.technicalcore.domain.model.PlayerId;

public interface RadiationCare {

    /** @return false also when the player is away */
    boolean needsMedicine(PlayerId player);

    /** @return whether one medicine was given */
    boolean treat(PlayerId player);
}
