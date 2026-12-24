package net.ofatech.technicalcore.domain.machine;

import java.util.function.LongSupplier;
import net.ofatech.technicalcore.domain.energy.Device;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.rule.Share;

/** Turns burn time into energy. The fire pauses while the buffer is full, so no fuel is wasted. */
public final class Generator implements Device {

    /**
     * What a broken generator leaves behind.
     *
     * @param burnMillis burn time left, kept on the dropped item
     * @param energyLost joules that were in its buffer
     */
    public record Broken(long burnMillis, long energyLost) {}

    private final long capacity;
    private final long watts;
    private final int celsius;
    private GeneratorData data;
    private boolean broken;

    /** @param capacity joules its buffer holds, at least what one millisecond of burning makes */
    public Generator(long capacity, long watts, GeneratorData data) {
        this(capacity, watts, data, 0);
    }

    /** @param celsius for one that makes heat: it gives only while its line is colder than this */
    public Generator(long capacity, long watts, GeneratorData data, int celsius) {
        this.celsius = celsius;
        if (watts < 1 || capacity * 1_000 < watts) {
            throw new DomainException("A buffer of " + capacity + " J is too small for " + watts + " W");
        }
        this.capacity = capacity;
        this.watts = watts;
        this.data = data;
    }

    /** @return joules its buffer holds */
    public long capacity() {
        return capacity;
    }

    public GeneratorData data() {
        return data;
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
        long left = millis;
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
        Broken result = new Broken(data.burnMillis(), data.energy());
        broken = true;
        data = new GeneratorData(0, 0, 0);
        return result;
    }
}
