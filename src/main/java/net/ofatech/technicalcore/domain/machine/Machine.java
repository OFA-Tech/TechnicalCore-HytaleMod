package net.ofatech.technicalcore.domain.machine;

import java.util.ArrayList;
import java.util.List;
import net.ofatech.technicalcore.domain.energy.Device;
import net.ofatech.technicalcore.domain.guard.DomainException;

/**
 * The job rules every machine follows. Items are always in the slots or inside the job, never in both.
 *
 * @param <S> an item stack
 */
public final class Machine<S> implements Device {

    /**
     * What a broken machine leaves behind. The items in its slots are not included, because Hytale drops those.
     *
     * @param energyLost joules that were in its buffer
     */
    public record Broken<S>(List<S> drops, long energyLost) {}

    private final long capacity;
    private final boolean typeMissing;
    private MachineData<S> data;
    private boolean broken;

    /** @param capacity joules its own buffer holds */
    public Machine(long capacity, MachineData<S> data) {
        this(capacity, false, data);
    }

    private Machine(long capacity, boolean typeMissing, MachineData<S> data) {
        this.capacity = capacity;
        this.typeMissing = typeMissing;
        this.data = data;
    }

    /** A machine whose addon is gone. It does nothing and keeps everything, but can still be broken. */
    public static <S> Machine<S> withoutType(MachineData<S> data) {
        return new Machine<>(0, true, data);
    }

    public MachineData<S> data() {
        return data;
    }

    @Override
    public long demand() {
        return broken ? 0 : Math.max(0, capacity - data.energy());
    }

    @Override
    public void receive(long joules) {
        if (joules < 0 || joules > demand()) {
            throw new DomainException("The buffer has no room for " + joules + " joules");
        }
        change(data.energy() + joules, data.job());
    }

    /**
     * Works on the current job, or starts the next one.
     *
     * @param next the recipe the input slots allow, or null
     * @param maxJoules the most energy it uses in this step
     */
    public MachineState step(Recipe<S> next, Slots<S> slots, long maxJoules) {
        if (maxJoules < 1) {
            throw new DomainException("A step needs energy to work with, not " + maxJoules);
        }
        if (broken) {
            return MachineState.BROKEN;
        }
        if (typeMissing) {
            return MachineState.TYPE_MISSING;
        }
        if (data.job() == null) {
            if (next == null) {
                return MachineState.IDLE;
            }
            if (!slots.fits(next.results())) {
                return MachineState.OUTPUT_FULL;
            }
            if (!slots.take(next.ingredients())) {
                return MachineState.IDLE;
            }
            change(data.energy(), new Job<>(next.ingredients(), next.results(), next.joules(), 0));
        }
        Job<S> job = data.job();
        if (!job.done()) {
            long pay = Math.min(Math.min(maxJoules, data.energy()), job.joules() - job.paid());
            if (pay == 0) {
                return MachineState.NO_POWER;
            }
            job = job.pay(pay);
            change(data.energy() - pay, job);
            if (!job.done()) {
                return MachineState.WORKING;
            }
        }
        if (!slots.add(job.results())) {
            return MachineState.OUTPUT_FULL;
        }
        change(data.energy(), null);
        return MachineState.FINISHED;
    }

    /** Empties the machine for good. A second call gives nothing. */
    public Broken<S> breakUp() {
        List<S> drops = new ArrayList<>(data.upgrades());
        drops.addAll(data.paidForTier());
        if (data.job() != null) {
            drops.addAll(data.job().contents());
        }
        Broken<S> result = new Broken<>(List.copyOf(drops), data.energy());
        broken = true;
        data = new MachineData<>(1, List.of(), List.of(), 0, null);
        return result;
    }

    private void change(long energy, Job<S> job) {
        data = new MachineData<>(data.tier(), data.upgrades(), data.paidForTier(), energy, job);
    }
}
