package net.ofatech.technicalcore.domain.rotation;

import java.util.function.LongSupplier;
import net.ofatech.technicalcore.domain.machine.Generator;
import net.ofatech.technicalcore.domain.machine.GeneratorData;

/** An engine that burns fuel like a generator does and turns a shaft with the energy. */
public final class FuelEngine implements Motor {

    private final Generator fire;
    private final StoredForce stored;

    /** @param fire makes {@link #watts} and holds the buffer. Only this engine may use it from now on. */
    public FuelEngine(Engine type, Generator fire) {
        this.fire = fire;
        this.stored =
                new StoredForce(type.ratedForce(), fire.capacity(), fire.data().energy());
    }

    /** @return the power of this engine at its top speed */
    public static long watts(Engine type) {
        return Math.max(1, type.ratedForce() * type.topSpeed() / 60);
    }

    public GeneratorData data() {
        return fire.data();
    }

    /** Burns fuel, see {@link Generator#step}. */
    public void step(long millis, LongSupplier nextFuel) {
        fire.step(millis, nextFuel);
        stored.changed(fire.data().energy());
    }

    /** Empties the engine for good. A second call gives nothing. */
    public Generator.Broken breakUp() {
        Generator.Broken broken = fire.breakUp();
        stored.changed(0);
        return broken;
    }

    @Override
    public long force() {
        return stored.now();
    }

    @Override
    public long offer() {
        return force() == 0 ? 0 : fire.offer();
    }

    @Override
    public void take(long joules) {
        fire.take(joules);
        stored.changed(fire.data().energy());
    }
}
