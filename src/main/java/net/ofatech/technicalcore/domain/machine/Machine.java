package net.ofatech.technicalcore.domain.machine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import net.ofatech.technicalcore.domain.energy.Device;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.MachineTanks;
import net.ofatech.technicalcore.domain.signal.Wiring;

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
    private boolean paysHeat = true;
    /** Whether a line took heat since the last {@link #loseHeat}, so a loaded machine gets one try. */
    private boolean heatTaken = true;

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

    /** @param mode what the face lets through on the channel, or null to leave it to the face being closed or not */
    public void setSide(String channel, Face face, SideMode mode) {
        Map<String, Map<Face, SideMode>> sides = new HashMap<>(data.sides());
        Map<Face, SideMode> faces = new HashMap<>(sides.getOrDefault(channel, Map.of()));
        if (mode == null) {
            faces.remove(face);
        } else {
            faces.put(face, mode);
        }
        if (faces.isEmpty()) {
            sides.remove(channel);
        } else {
            sides.put(channel, Map.copyOf(faces));
        }
        data = new MachineData<>(
                data.tier(),
                data.upgrades(),
                data.paidForTier(),
                data.energy(),
                data.jobs(),
                data.tanks(),
                data.heat(),
                data.heatCelsius(),
                sides,
                data.wiring());
    }

    private boolean paused;

    public void wire(Wiring wiring) {
        data = new MachineData<>(
                data.tier(),
                data.upgrades(),
                data.paidForTier(),
                data.energy(),
                data.jobs(),
                data.tanks(),
                data.heat(),
                data.heatCelsius(),
                data.sides(),
                wiring);
    }

    /** A paused machine takes no power. */
    public void pause(boolean pause) {
        paused = pause;
    }

    @Override
    public long demand() {
        return broken || paused ? 0 : Math.max(0, capacity - data.energy());
    }

    @Override
    public void receive(long joules) {
        if (joules < 0 || joules > demand()) {
            throw new DomainException("The buffer has no room for " + joules + " joules");
        }
        // A sleeping machine wakes when its data is replaced, so nothing arriving must replace nothing.
        if (joules > 0) {
            change(data.energy() + joules, data.jobs());
        }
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
            } else if (energyIn.isPresent() && covers(energyIn.getAsLong(), next.joules(), next.made(), next.heat())) {
                // Built first: a job that cannot be made must not cost its ingredients.
                Job<S> job = new Job<>(
                        next.ingredients(),
                        next.results(),
                        next.joules(),
                        0,
                        next.chances(),
                        next.used(),
                        next.made(),
                        spare(energyIn.getAsLong(), next.joules(), next.made(), next.heat()),
                        false,
                        next.heat());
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
                // No save runs between the two: the machine is saved after its step.
                give(job.heat());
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

    /**
     * Says which energy this machine can make of the power it pays.
     *
     * @param contents whether it counts as energy in what the machine pours out
     * @param heat whether it can come out again as heat
     */
    public void pays(boolean contents, boolean heat) {
        paysContents = contents;
        paysHeat = heat;
    }

    /** The one energy check of a job: what it pours and the heat it gives are no more than what goes in. */
    public boolean covers(long energyIn, long joules, List<MachineTanks.Output> made, RecipeHeat heat) {
        return covers(energyIn, paysContents ? joules : 0, made)
                && covers(energyIn - heat.gives(), paysHeat ? joules : 0, made);
    }

    /** @return the temperature the first unpaid job needs, or -1 if no job is unpaid */
    public int heatNeeded() {
        return data.jobs().stream()
                .filter(job -> !job.done())
                .mapToInt(job -> job.heat().needs())
                .findFirst()
                .orElse(-1);
    }

    /**
     * @param most the most heat each job takes in this step
     * @return what the unpaid jobs can take from a line hotter than {@link #heatNeeded()}
     */
    public long heatWanted(long most) {
        return data.jobs().stream()
                .filter(servedByHeat())
                .mapToLong(job -> Math.min(most, job.joules() - job.paid()))
                .sum();
    }

    /** Pays heat straight into the jobs, so the temperature it was taken at is the one they need. */
    public void heat(long joules, long most, IntSupplier roll) {
        List<Job<S>> jobs = new ArrayList<>(data.jobs());
        Predicate<Job<S>> served = servedByHeat();
        long left = joules;
        for (int i = 0; i < jobs.size() && left > 0; i++) {
            Job<S> job = jobs.get(i);
            if (served.test(job)) {
                long pay = Math.min(Math.min(most, job.joules() - job.paid()), left);
                jobs.set(i, job.pay(pay, roll));
                left -= pay;
            }
        }
        change(data.energy(), jobs);
    }

    private Predicate<Job<S>> servedByHeat() {
        int needed = heatNeeded();
        return job -> !job.done() && job.heat().needs() <= needed;
    }

    /** @return joules of heat the jobs delivered and no line has taken yet */
    public long heatOwed() {
        return data.heat();
    }

    /** @return how hot the owed heat is, the lowest of the jobs it came from */
    public int heatCelsius() {
        return data.heatCelsius();
    }

    public void takeHeat(long joules) {
        if (joules > 0) {
            owe(data.heat() - joules, data.heatCelsius());
            heatTaken = true;
        }
    }

    /**
     * Called once a step. Heat that no line took any of since the last call has nowhere to go; a line that only takes
     * it slowly keeps the rest waiting.
     *
     * @return the heat that is now gone
     */
    public long loseHeat() {
        boolean taken = heatTaken;
        heatTaken = false;
        if (taken || data.heat() == 0) {
            return 0;
        }
        long lost = data.heat();
        owe(0, 0);
        return lost;
    }

    private void owe(long heat, int celsius) {
        data = new MachineData<>(
                data.tier(),
                data.upgrades(),
                data.paidForTier(),
                data.energy(),
                data.jobs(),
                data.tanks(),
                heat,
                heat == 0 ? 0 : celsius,
                data.sides(),
                data.wiring());
    }

    private void give(RecipeHeat given) {
        if (given.gives() > 0) {
            owe(
                    Math.addExact(data.heat(), given.gives()),
                    data.heat() == 0 ? given.givenCelsius() : Math.min(data.heatCelsius(), given.givenCelsius()));
        }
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

    /**
     * What a rule may still add in contents. Only asked of a job that {@link #covers} allows. A number too large to
     * count is nothing left over.
     */
    private long spare(long energyIn, long joules, List<MachineTanks.Output> made, RecipeHeat heat) {
        try {
            long poured = Math.subtractExact(energy(made), energyIn);
            long contents = Math.subtractExact(paysContents ? joules : 0, poured);
            long all = Math.subtractExact(paysHeat ? joules : 0, Math.addExact(poured, heat.gives()));
            // Without heat only the first counts, as before heat existed.
            return heat.gives() == 0 ? contents : Math.min(contents, all);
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
        data = new MachineData<>(
                data.tier() + 1,
                data.upgrades(),
                all,
                data.energy(),
                data.jobs(),
                data.tanks(),
                data.heat(),
                data.heatCelsius(),
                data.sides(),
                data.wiring());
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
        data = new MachineData<>(
                data.tier(),
                upgrades,
                data.paidForTier(),
                data.energy(),
                data.jobs(),
                data.tanks(),
                data.heat(),
                data.heatCelsius(),
                data.sides(),
                data.wiring());
    }

    private void change(long energy, List<Job<S>> jobs) {
        data = new MachineData<>(
                data.tier(),
                data.upgrades(),
                data.paidForTier(),
                energy,
                jobs,
                data.tanks(),
                data.heat(),
                data.heatCelsius(),
                data.sides(),
                data.wiring());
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
                tanks.none() ? data.tanks() : tanks.stored(),
                data.heat(),
                data.heatCelsius(),
                data.sides(),
                data.wiring());
    }
}
