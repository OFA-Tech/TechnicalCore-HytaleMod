package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.energy.LineLoad;
import net.ofatech.technicalcore.domain.guard.DomainException;

/** Keeps its charge when it is broken. */
public final class Battery {

    private final long capacity;
    private long energy;

    public Battery(long capacity, long energy) {
        if (capacity < 0 || energy < 0) {
            throw new DomainException("Impossible battery: " + energy + " of " + capacity);
        }
        this.capacity = capacity;
        this.energy = energy;
    }

    public long energy() {
        return energy;
    }

    /** A battery above its limit, for example after an admin lowered it, counts as full, so it only gives. */
    public LineLoad.Battery forStep(long perStep) {
        return new LineLoad.Battery(energy, Math.max(capacity, energy), perStep);
    }

    /** @param joules what it gains, or loses if negative */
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
