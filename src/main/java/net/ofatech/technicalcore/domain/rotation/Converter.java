package net.ofatech.technicalcore.domain.rotation;

import net.ofatech.technicalcore.domain.energy.Device;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * Turns electricity into rotation or back and keeps only a fixed share of it. What goes in and what comes out are the same both ways;
 * only the lines they are attached to differ.
 */
public final class Converter {

    private final long capacity;
    private final int kept;
    private final StoredForce stored;
    private ConverterData data;
    /** Joules it may still take in this step. */
    private long allowed = Long.MAX_VALUE;
    /** The part of the next allowed joule, in thousandths. */
    private long allowedRest;

    private final Device input = new Device() {
        @Override
        public long demand() {
            long room = capacity - data.energy();
            return room <= 0 ? 0 : Math.min(allowed, (room * 1_000 + 999 - data.thousandths()) / kept);
        }

        @Override
        public void receive(long joules) {
            long thousandths = joules * kept + data.thousandths();
            data = new ConverterData(data.energy() + thousandths / 1_000, (int) (thousandths % 1_000));
            if (allowed != Long.MAX_VALUE) {
                allowed -= joules;
            }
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
     * @param kept thousandths of the energy that are left after converting, 1 to 1,000
     */
    public Converter(long capacity, long force, int kept, ConverterData data) {
        this.capacity = capacity;
        Guard.inRange(kept, 1, 1_000, "kept");
        this.kept = kept;
        this.stored = new StoredForce(force, capacity, data.energy());
        this.data = data;
    }

    public ConverterData data() {
        return data;
    }

    /** Lets it take in only this much in the next step. */
    public void limit(long watts, int millis) {
        long thousandths = watts * millis + allowedRest;
        allowed = thousandths / 1_000;
        allowedRest = thousandths % 1_000;
    }

    public void noLimit() {
        allowed = Long.MAX_VALUE;
        allowedRest = 0;
    }

    /** @return the side that uses energy: a load on the shaft, or a machine on the cable */
    public Device input() {
        return input;
    }

    /** @return the side that gives energy to a cable */
    public Device supply() {
        return supply;
    }

    /** @return the side that warms a line of heat, up to this temperature */
    public Device warming(int celsius) {
        return new Device() {
            @Override
            public long offer() {
                return data.energy();
            }

            @Override
            public void take(long joules) {
                Converter.this.take(joules);
            }

            @Override
            public int celsius() {
                return celsius;
            }
        };
    }

    /** @return the side that turns a shaft */
    public Motor output() {
        return output;
    }

    private void take(long joules) {
        if (joules < 0 || joules > data.energy()) {
            throw new DomainException("The converter does not hold " + joules + " joules");
        }
        data = new ConverterData(data.energy() - joules, data.thousandths());
        stored.changed(data.energy());
    }
}
