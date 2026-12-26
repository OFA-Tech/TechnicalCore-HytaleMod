package net.ofatech.technicalcore.domain.machine;

import java.util.function.LongSupplier;
import java.util.function.Predicate;
import net.ofatech.technicalcore.domain.energy.Device;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.liquid.Tank;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.rule.Share;

/** Turns burn time into energy. The fire pauses while the buffer is full, so no fuel is wasted. */
public final class Generator implements Device {

    /**
     * What a broken generator leaves behind.
     *
     * @param burnMillis burn time left, kept on the dropped item
     * @param energyLost joules that were in its buffer
     */
    public record Broken(long burnMillis, long energyLost, TankData fuel) {

        public Broken(long burnMillis, long energyLost) {
            this(burnMillis, energyLost, TankData.EMPTY);
        }
    }

    private final long capacity;
    private final long watts;
    private final int celsius;
    private GeneratorData data;
    private final Tank fuel;
    private boolean broken;

    /** @param capacity joules its buffer holds, at least what one millisecond of burning makes */
    public Generator(long capacity, long watts, GeneratorData data) {
        this(capacity, watts, data, 0);
    }

    /** @param celsius for one that makes heat: it gives only while its line is colder than this */
    public Generator(long capacity, long watts, GeneratorData data, int celsius) {
        this(capacity, watts, data, celsius, 0, content -> false);
    }

    /**
     * @param millilitres what its fuel tank holds, 0 if it has none
     * @param fuels which liquids the tank takes
     */
    public Generator(
            long capacity, long watts, GeneratorData data, int celsius, long millilitres, Predicate<String> fuels) {
        this.fuel = new Tank(ContentKind.LIQUIDS, millilitres, data.fuel(), fuels);
        this.celsius = celsius;
        if (watts < 1 || capacity * 1_000 < watts) {
            throw new DomainException("A buffer of " + capacity + " J is too small for " + watts + " W");
        }
        this.capacity = capacity;
        this.watts = watts;
        this.data = data;
    }

    private int speed = 1;

    /** Burns its fuel this many times as fast as the watts it was made with. */
    public void burnFaster(int times) {
        this.speed = times;
    }

    /** @return joules its buffer holds */
    public long capacity() {
        return capacity;
    }

    public GeneratorData data() {
        return new GeneratorData(data.burnMillis(), data.energy(), data.millijoules(), fuel.data());
    }

    /** @return the tank pipes fill */
    public Tank fuel() {
        return fuel;
    }

    /**
     * Uses up the fewest millilitres of the tank's liquid that burn for a second, or all of it if it holds less.
     *
     * @param joules what a millilitre of it carries, or 0 if it does not burn
     * @return how long that burns, in milliseconds, rounded down
     */
    public long burnTank(long joules) {
        long held = fuel.data().amount();
        if (broken || held == 0 || joules <= 0) {
            return 0;
        }
        long millilitres = Math.min(held, (watts + joules - 1) / joules);
        fuel.drain(millilitres);
        return millilitres * joules * 1_000 / watts;
    }

    /**
     * Burns for up to {@code millis}.
     *
     * @param nextFuel uses up one fuel item and returns its burn time in milliseconds, or 0 if there is none. Only
     *     asked while there is room for the energy.
     */
    public void step(long millis, LongSupplier nextFuel) {
        if (broken) {
            return;
        }
        long left = millis * speed;
        while (left > 0 && data.energy() < capacity) {
            long burn = data.burnMillis();
            if (burn == 0) {
                burn = nextFuel.getAsLong();
                if (burn <= 0) {
                    return;
                }
            }
            long room = (capacity - data.energy()) * 1_000 + 999 - data.millijoules();
            long time = Math.min(Math.min(left, burn), room / watts);
            long made = data.millijoules() + time * watts;
            data = new GeneratorData(burn - time, data.energy() + made / 1_000, made % 1_000);
            if (time == 0) {
                return;
            }
            left -= time;
        }
    }

    /** Makes a share of its power without fuel. What does not fit into the buffer is gone. */
    public void make(long millis, Share share) {
        if (broken) {
            return;
        }
        long made = data.millijoules() + millis * share.part(watts);
        long energy = data.energy() + made / 1_000;
        data = energy >= capacity
                ? new GeneratorData(data.burnMillis(), capacity, 0)
                : new GeneratorData(data.burnMillis(), energy, made % 1_000);
    }

    @Override
    public int celsius() {
        return celsius;
    }

    @Override
    public long offer() {
        return data.energy();
    }

    @Override
    public void take(long joules) {
        if (joules < 0 || joules > data.energy()) {
            throw new DomainException("The generator does not hold " + joules + " joules");
        }
        data = new GeneratorData(data.burnMillis(), data.energy() - joules, data.millijoules());
    }

    /** Empties the generator for good. A second call gives nothing. */
    public Broken breakUp() {
        Broken result = new Broken(data.burnMillis(), data.energy(), fuel.data());
        broken = true;
        data = new GeneratorData(0, 0, 0);
        fuel.restore(TankData.EMPTY);
        return result;
    }
}
