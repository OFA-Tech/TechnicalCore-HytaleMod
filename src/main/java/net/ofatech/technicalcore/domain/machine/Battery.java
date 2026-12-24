package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.energy.Device;
import net.ofatech.technicalcore.domain.energy.LineLoad;
import net.ofatech.technicalcore.domain.energy.Step;
import net.ofatech.technicalcore.domain.guard.DomainException;

/** Keeps its charge when it is broken. */
public final class Battery implements Device {

    private final BatteryType type;
    private long energy;

    public Battery(BatteryType type, long energy) {
        if (energy < 0) {
            throw new DomainException("A battery cannot hold " + energy + " joules");
        }
        this.type = type;
        this.energy = energy;
    }

    public long energy() {
        return energy;
    }

    /** A battery above its limit, for example after an admin lowered it, counts as full, so it only gives. */
    @Override
    public LineLoad.Battery battery(Step step) {
        return new LineLoad.Battery(energy, Math.max(type.capacity(), energy), step.joules(type.watts()));
    }

    @Override
    public void change(long joules) {
        if (energy + joules < 0) {
            throw new DomainException("The battery does not hold " + -joules + " joules");
        }
        energy += joules;
    }

    /** @return the charge for its item. A second call gives nothing. */
    public long breakUp() {
        long charge = energy;
        energy = 0;
        return charge;
    }
}
