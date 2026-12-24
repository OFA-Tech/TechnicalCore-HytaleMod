package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import net.ofatech.technicalcore.domain.guard.DomainException;

/**
 * What a machine saves.
 *
 * @param paidForTier the items its tier upgrades really cost, given back when it breaks
 * @param energy joules in its own buffer
 * @param job the started job, or null
 */
public record MachineData<S>(int tier, List<S> upgrades, List<S> paidForTier, long energy, Job<S> job) {

    public MachineData {
        upgrades = List.copyOf(upgrades);
        paidForTier = List.copyOf(paidForTier);
        if (tier < 1 || energy < 0) {
            throw new DomainException("Impossible machine: tier " + tier + ", " + energy + " joules");
        }
    }
}
