package net.ofatech.technicalcore.domain.rotation;

import net.ofatech.technicalcore.domain.energy.Device;
import net.ofatech.technicalcore.domain.guard.DomainException;

/**
 * Turns electricity into rotation or back and loses a tenth. What goes in and what comes out are the same both ways;
 * only the lines they are attached to differ.
 */
public final class Converter {

    private static final int KEPT_TENTHS = 9;

    private final long capacity;
    private final StoredForce stored;
    private ConverterData data;

    private final Device input = new Device() {
        @Override
        public long demand() {
            long room = capacity - data.energy();
            return room <= 0 ? 0 : (room * 10 + 9 - data.tenths()) / KEPT_TENTHS;
        }

        @Override
        public void receive(long joules) {
            long tenths = joules * KEPT_TENTHS + data.tenths();
            data = new ConverterData(data.energy() + tenths / 10, (int) (tenths % 10));
            stored.changed(data.energy());
        }
    };

    private final Device supply = new Device() {
        @Override
        public long offer() {
            return data.energy();
        }

        @Override
        public void take(long joules) {
            Converter.this.take(joules);
        }
    };

    private final Motor output = new Motor() {
        @Override
        public long force() {
            return stored.now();
        }

        @Override
        public long offer() {
            return force() == 0 ? 0 : data.energy();
        }

        @Override
        public void take(long joules) {
            Converter.this.take(joules);
        }
    };

    /**
     * @param capacity joules its buffer holds
     * @param force joules per turn it gives to a shaft
     */
    public Converter(long capacity, long force, ConverterData data) {
        this.capacity = capacity;
        this.stored = new StoredForce(force, capacity, data.energy());
        this.data = data;
    }

    public ConverterData data() {
        return data;
    }

    /** @return the side that uses energy: a load on the shaft, or a machine on the cable */
    public Device input() {
        return input;
    }

    /** @return the side that gives energy to a cable */
    public Device supply() {
        return supply;
    }

    /** @return the side that turns a shaft */
    public Motor output() {
        return output;
    }

    private void take(long joules) {
        if (joules < 0 || joules > data.energy()) {
            throw new DomainException("The converter does not hold " + joules + " joules");
        }
        data = new ConverterData(data.energy() - joules, data.tenths());
        stored.changed(data.energy());
    }
}
