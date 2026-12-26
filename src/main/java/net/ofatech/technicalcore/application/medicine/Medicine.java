package net.ofatech.technicalcore.application.medicine;

import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.game.Bottle;
import net.ofatech.technicalcore.domain.ports.game.RadiationCare;
import net.ofatech.technicalcore.domain.ports.system.Log;

/** One drink of radiation medicine. */
public final class Medicine {

    public enum Outcome {
        TREATED,
        NOTHING_TO_TREAT,
        NO_ITEM,
        FAILED
    }

    private final RadiationCare care;
    private final Log log;
    private boolean failed;

    public Medicine(RadiationCare care, Log log) {
        this.care = care;
        this.log = log;
    }

    public Outcome drink(PlayerId player, Bottle bottle) {
        boolean taken = false;
        Outcome outcome = Outcome.FAILED;
        try {
            if (!care.needsMedicine(player)) {
                return Outcome.NOTHING_TO_TREAT;
            }
            taken = bottle.take();
            if (!taken) {
                return Outcome.NO_ITEM;
            }
            // Asked again: whoever died or left since would lose the item.
            if (!care.needsMedicine(player)) {
                outcome = Outcome.NOTHING_TO_TREAT;
            } else if (care.treat(player)) {
                outcome = Outcome.TREATED;
            }
        } catch (RuntimeException e) {
            if (!failed) {
                failed = true;
                log.error("Could not treat a player with radiation medicine", e);
            }
        }
        if (taken && outcome != Outcome.TREATED) {
            bottle.giveBack();
        }
        return outcome;
    }
}
