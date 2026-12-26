package net.ofatech.technicalcore.infrastructure.platforms.hytale.medicine;

import net.ofatech.sciencecore.api.RadiationApi;
import net.ofatech.sciencecore.domain.model.radiation.Dose;
import net.ofatech.sciencecore.domain.result.Result;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.game.RadiationCare;

/** ScienceCore's doses. Not {@code actingFor}: with a player's rights only an admin may change a dose. */
public final class ScienceCare implements RadiationCare {

    private static final String MOD = "OFATech:TechnicalCore";

    private final RadiationApi radiation;

    public ScienceCare(RadiationApi radiation) {
        this.radiation = radiation;
    }

    @Override
    public boolean needsMedicine(PlayerId player) {
        Result<Dose> dose = radiation.dose(science(player));
        return dose.isSuccess() && dose.value().quick() > 0;
    }

    @Override
    public boolean treat(PlayerId player) {
        return radiation.treat(MOD, science(player), 1).isSuccess();
    }

    private static net.ofatech.sciencecore.domain.model.PlayerId science(PlayerId player) {
        return new net.ofatech.sciencecore.domain.model.PlayerId(player.value());
    }
}
