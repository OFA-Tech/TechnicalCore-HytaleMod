package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import java.util.Map;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.MachineTanks;
import net.ofatech.technicalcore.domain.signal.Wiring;

/**
 * What a machine saves.
 *
 * @param paidForTier the items its tier upgrades really cost, given back when it breaks
 * @param energy joules in its own buffer
 * @param jobs the started jobs
 * @param tanks what its tanks hold
 * @param heat joules that delivered jobs give off and no line has taken yet
 * @param heatCelsius how hot that heat is
 * @param sides by channel id, the faces set by name; any other face is off if it is closed and both ways if not
 * @param wiring when it runs, and the switch it listens to
 */
public record MachineData<S>(
        int tier,
        List<S> upgrades,
        List<S> paidForTier,
        long energy,
        List<Job<S>> jobs,
        List<MachineTanks.Stored> tanks,
        long heat,
        int heatCelsius,
        Map<String, Map<Face, SideMode>> sides,
        Wiring wiring) {

    public MachineData(
            int tier,
            List<S> upgrades,
            List<S> paidForTier,
            long energy,
            List<Job<S>> jobs,
            List<MachineTanks.Stored> tanks,
            long heat,
            int heatCelsius) {
        this(tier, upgrades, paidForTier, energy, jobs, tanks, heat, heatCelsius, Map.of(), Wiring.ALWAYS);
    }

    public MachineData(
            int tier,
            List<S> upgrades,
            List<S> paidForTier,
            long energy,
            List<Job<S>> jobs,
            List<MachineTanks.Stored> tanks) {
        this(tier, upgrades, paidForTier, energy, jobs, tanks, 0, 0);
    }

    /** A machine with nothing in any tank. */
    public MachineData(int tier, List<S> upgrades, List<S> paidForTier, long energy, List<Job<S>> jobs) {
        this(tier, upgrades, paidForTier, energy, jobs, List.of());
    }

    public MachineData {
        upgrades = List.copyOf(upgrades);
        paidForTier = List.copyOf(paidForTier);
        jobs = List.copyOf(jobs);
        tanks = List.copyOf(tanks);
        sides = Map.copyOf(sides);
        if (tanks.stream()
                        .map(tank -> List.of(tank.input(), tank.index()))
                        .distinct()
                        .count()
                != tanks.size()) {
            throw new DomainException("A tank is saved twice");
        }
        if (tier < 1 || energy < 0 || heat < 0) {
            throw new DomainException("Impossible machine: tier " + tier + ", " + energy + " joules");
        }
    }
}
