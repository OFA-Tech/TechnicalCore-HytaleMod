package net.ofatech.technicalcore.domain.machine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;
import java.util.function.UnaryOperator;
import net.ofatech.technicalcore.domain.energy.Device;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.liquid.MachineTanks;

/**
 * The job rules every machine follows. Items are always in the slots or inside the job, never in both; contents are in
 * the tanks or inside the job.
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

    private final boolean typeMissing;
    private long capacity;
    private MachineData<S> data;
    private boolean broken;

    private boolean paysContents = true;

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
        change(data.energy() + joules, data.jobs());
    }

    /** An upgrade may change what the buffer holds. Energy above it stays until it is used. */
    public void resize(long newCapacity) {
        capacity = typeMissing ? 0 : newCapacity;
    }

    /** {@link #step(Recipe, Slots, long, int)} for a machine that works on one job at a time. */
    public MachineState step(Recipe<S> next, Slots<S> slots, long maxJoules) {
        return step(next, slots, maxJoules, 1);
    }

    /**
     * Starts the next job if there is room for one, works on every job and delivers the finished ones.
     *
     * @param next the recipe the input slots allow, or null
     * @param maxJoules the most energy each job uses in this step
     * @param maxJobs how many jobs run at once. Jobs above it, started before it went down, still finish.
     */
    public MachineState step(Recipe<S> next, Slots<S> slots, long maxJoules, int maxJobs) {
        return step(
                next,
                slots,
                maxJoules,
                maxJobs,
                () -> ThreadLocalRandom.current().nextInt(1_000));
    }

    /** @param roll gives 0 to 999, asked once for each result that is not certain, when its job is done */
    public MachineState step(Recipe<S> next, Slots<S> slots, long maxJoules, int maxJobs, IntSupplier roll) {
        return step(next, slots, new MachineTanks(List.of(), List.of(), content -> 0), maxJoules, maxJobs, roll);
    }

    public MachineState step(
            Recipe<S> next, Slots<S> slots, MachineTanks tanks, long maxJoules, int maxJobs, IntSupplier roll) {
        if (maxJoules < 1) {
            throw new DomainException("A step needs energy to work with, not " + maxJoules);
        }
        return step(next, slots, tanks, maxJoules, maxJobs, roll, null);
    }

    /**
     * @param maxJoules 0 to let no job go on
     * @param finish what the machine's rule makes of a job whose work is done, null while it waits; or null if the
     *     machine has no rule
     */
    public MachineState step(
            Recipe<S> next,
            Slots<S> slots,
            MachineTanks tanks,
            long maxJoules,
            int maxJobs,
            IntSupplier roll,
            UnaryOperator<Job<S>> finish) {
        if (maxJoules < 0) {
            throw new DomainException("A step needs energy to work with, not " + maxJoules);
        }
        if (broken) {
            return MachineState.BROKEN;
        }
        if (typeMissing) {
            return MachineState.TYPE_MISSING;
        }
        boolean full = false;
        if (next != null && data.jobs().size() < maxJobs) {
            OptionalLong energyIn = tanks.energyOf(next.used());
            if (!room(next, slots, tanks)) {
                full = true;
            } else if (energyIn.isPresent() && covers(energyIn.getAsLong(), counted(next.joules()), next.made())) {
                // Built first: a job that cannot be made must not cost its ingredients.
                Job<S> job = new Job<>(
                        next.ingredients(),
                        next.results(),
                        next.joules(),
                        0,
                        next.chances(),
                        next.used(),
                        next.made(),
                        spare(energyIn.getAsLong(), counted(next.joules()), next.made()),
                        false);
                Runnable undo = tanks.snapshot();
                boolean taken = false;
                try {
                    // Contents first: they can be put back, items cannot.
                    taken = tanks.take(next.used()).isPresent() && slots.take(next.ingredients());
                } finally {
                    if (!taken) {
                        undo.run();
                    }
                }
                if (taken) {
                    List<Job<S>> jobs = new ArrayList<>(data.jobs());
                    jobs.add(job);
                    change(data.energy(), jobs, tanks);
                }
            }
        }
        boolean worked = false;
        boolean starved = false;
        for (int i = 0; i < data.jobs().size(); i++) {
            Job<S> job = data.jobs().get(i);
            if (job.done()) {
                continue;
            }
            long pay = Math.min(Math.min(maxJoules, data.energy()), job.joules() - job.paid());
            if (pay == 0) {
                starved = true;
                continue;
            }
            List<Job<S>> jobs = new ArrayList<>(data.jobs());
            jobs.set(i, job.pay(pay, roll));
            change(data.energy() - pay, jobs);
            worked |= !jobs.get(i).done();
        }
        boolean finished = false;
        List<Job<S>> left = new ArrayList<>(data.jobs());
        for (int i = 0; i < left.size(); ) {
            Job<S> job = left.get(i);
            if (finish != null && job.done() && !job.finished()) {
                Job<S> after = finish.apply(job);
                if (after == null) {
                    i++;
                    continue;
                }
                job = after;
                // Kept at once, so it is never asked twice.
                left.set(i, job);
                change(data.energy(), left);
            }
            if (job.done() && deliver(job, slots, tanks)) {
                // Off the list at once: a later delivery that throws must not bring this one twice.
                left.remove(i);
                change(data.energy(), left, tanks);
                finished = true;
            } else {
                full |= job.done();
                i++;
            }
        }
        // The first one now is the last one next time, so little power reaches them all.
        if (worked || starved) {
            Collections.rotate(left, -1);
        }
        change(data.energy(), left);
        if (finished) {
            return MachineState.FINISHED;
        }
        if (worked) {
            return MachineState.WORKING;
        }
        if (starved) {
            return MachineState.NO_POWER;
        }
        return full ? MachineState.OUTPUT_FULL : MachineState.IDLE;
    }

    /** Whether everything the running jobs and this one make has somewhere to go. */
    public boolean room(Recipe<S> next, Slots<S> slots, MachineTanks tanks) {
        List<S> pending = new ArrayList<>();
        data.jobs().forEach(job -> pending.addAll(job.results()));
        pending.addAll(next.results());
        List<MachineTanks.Output> poured = new ArrayList<>();
        data.jobs().forEach(job -> poured.addAll(job.made()));
        poured.addAll(next.made());
        return slots.fits(pending) && tanks.fits(poured);
    }

    private static <S> boolean deliver(Job<S> job, Slots<S> slots, MachineTanks tanks) {
        Runnable undo = tanks.snapshot();
        boolean given = false;
        try {
            given = tanks.add(job.made()) && slots.add(job.results());
        } finally {
            if (!given) {
                undo.run();
            }
        }
        return given;
    }

    /** Says that the power this machine pays does not count as energy in what it pours out. */
    public void powerPaysNoContents() {
        paysContents = false;
    }

    private long counted(long joules) {
        return paysContents ? joules : 0;
    }

    /** An energy too large to count pays for nothing. */
    public static boolean covers(long energyIn, long joules, List<MachineTanks.Output> made) {
        try {
            // Both are 0 or more, so the difference cannot overflow.
            return energy(made) - energyIn <= joules;
        } catch (ArithmeticException e) {
            return false;
        }
    }

    /** Only asked of a job that {@link #covers} allows. A number too large to count is nothing left over. */
    private static long spare(long energyIn, long joules, List<MachineTanks.Output> made) {
        try {
            return Math.subtractExact(joules, Math.subtractExact(energy(made), energyIn));
        } catch (ArithmeticException e) {
            return 0;
        }
    }

    /** @throws ArithmeticException if it is too much to count */
    public static long energy(List<MachineTanks.Output> contents) {
        return contents.stream()
                .mapToLong(output ->
                        Math.multiplyExact(output.data().amount(), output.data().worth()))
                .reduce(0, Math::addExact);
    }

    /**
     * @param slots how many upgrades fit
     * @return whether the upgrade is now inside the machine
     */
    public boolean addUpgrade(S upgrade, int slots) {
        if (broken || data.upgrades().size() >= slots) {
            return false;
        }
        List<S> upgrades = new ArrayList<>(data.upgrades());
        upgrades.add(upgrade);
        change(upgrades);
        return true;
    }

    /** @return the upgrade that was taken out, or empty if there is none with this number */
    public Optional<S> removeUpgrade(int index) {
        if (index < 0 || index >= data.upgrades().size()) {
            return Optional.empty();
        }
        List<S> upgrades = new ArrayList<>(data.upgrades());
        S removed = upgrades.remove(index);
        change(upgrades);
        return Optional.of(removed);
    }

    /**
     * Goes up one tier. The job and the energy stay.
     *
     * @param newCapacity joules its buffer holds from now on
     * @param paid the items this cost, given back when it breaks
     */
    public void raiseTier(long newCapacity, List<S> paid) {
        if (broken) {
            throw new DomainException("A broken machine has no tier");
        }
        List<S> all = new ArrayList<>(data.paidForTier());
        all.addAll(paid);
        data = new MachineData<>(data.tier() + 1, data.upgrades(), all, data.energy(), data.jobs(), data.tanks());
        capacity = newCapacity;
    }

    /** Empties the machine for good. A second call gives nothing. */
    public Broken<S> breakUp() {
        List<S> drops = new ArrayList<>(data.upgrades());
        drops.addAll(data.paidForTier());
        data.jobs().forEach(job -> drops.addAll(job.contents()));
        Broken<S> result = new Broken<>(List.copyOf(drops), data.energy());
        broken = true;
        data = new MachineData<>(1, List.of(), List.of(), 0, List.of());
        return result;
    }

    private void change(List<S> upgrades) {
        data = new MachineData<>(data.tier(), upgrades, data.paidForTier(), data.energy(), data.jobs(), data.tanks());
    }

    private void change(long energy, List<Job<S>> jobs) {
        data = new MachineData<>(data.tier(), data.upgrades(), data.paidForTier(), energy, jobs, data.tanks());
    }

    /** What a pipe moved in or out of the tanks. */
    public void keep(MachineTanks tanks) {
        change(data.energy(), data.jobs(), tanks);
    }

    /** Jobs and tanks change in one record, so that no save can hold one without the other. */
    private void change(long energy, List<Job<S>> jobs, MachineTanks tanks) {
        // A step without tanks must not forget saved ones.
        data = new MachineData<>(
                data.tier(),
                data.upgrades(),
                data.paidForTier(),
                energy,
                jobs,
                tanks.none() ? data.tanks() : tanks.stored());
    }
}
