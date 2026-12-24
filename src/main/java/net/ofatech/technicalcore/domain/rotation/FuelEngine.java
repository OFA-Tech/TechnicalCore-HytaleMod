package net.ofatech.technicalcore.domain.rotation;

import net.ofatech.technicalcore.domain.machine.Generator;

/** An engine that burns fuel like a generator does and turns a shaft with the energy. */
public final class FuelEngine implements Motor {

    private final Generator fire;
    private final StoredForce stored;

    /** @param fire makes {@link #watts} and holds the buffer */
    public FuelEngine(Engine type, Generator fire) {
        this.fire = fire;
        this.stored = new StoredForce(type.ratedForce(), fire.capacity());
    }

    /** @return the power of this engine at its top speed */
    public static long watts(Engine type) {
        return Math.max(1, type.ratedForce() * type.topSpeed() / 60);
    }

    public Generator fire() {
        return fire;
    }

    @Override
    public long force() {
        return stored.at(fire.data().energy());
    }

    @Override
    public long offer() {
        return force() == 0 ? 0 : fire.offer();
    }

    @Override
    public void take(long joules) {
        fire.take(joules);
    }
}
