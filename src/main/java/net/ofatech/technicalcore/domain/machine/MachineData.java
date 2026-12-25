package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.liquid.MachineTanks;

/**
 * What a machine saves.
 *
 * @param paidForTier the items its tier upgrades really cost, given back when it breaks
 * @param energy joules in its own buffer
 * @param jobs the started jobs
 * @param tanks what its tanks hold
 */
public record MachineData<S>(
        int tier,
        List<S> upgrades,
        List<S> paidForTier,
        long energy,
        List<Job<S>> jobs,
        List<MachineTanks.Stored> tanks) {
    /** A machine with nothing in any tank. */
    public MachineData(int tier, List<S> upgrades, List<S> paidForTier, long energy, List<Job<S>> jobs) {
        this(tier, upgrades, paidForTier, energy, jobs, List.of());
    }

    public MachineData {
        upgrades = List.copyOf(upgrades);
        paidForTier = List.copyOf(paidForTier);
        jobs = List.copyOf(jobs);
        tanks = List.copyOf(tanks);
        if (tanks.stream()
                        .map(tank -> List.of(tank.input(), tank.index()))
                        .distinct()
                        .count()
                != tanks.size()) {
            throw new DomainException("A tank is saved twice");
        }
        if (tier < 1 || energy < 0) {
            throw new DomainException("Impossible machine: tier " + tier + ", " + energy + " joules");
        }
    }
}
