package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.guard.Guard;

/** A block that stores power, for example a battery. */
public final class StoreType {

    private record Values(String kind, long capacity, long watts) {}

    private final Values values;

    private StoreType(Values values) {
        Guard.notBlank(values.kind, "kind");
        Guard.inRange(values.capacity, 1, Cable.MAX, "capacity");
        Guard.inRange(values.watts, 1, Cable.MAX, "watts");
        this.values = values;
    }

    /**
     * @param kind id of the kind of power
     * @param capacity joules it holds
     * @param watts power it takes or gives
     */
    public static StoreType of(String kind, long capacity, long watts) {
        return new StoreType(new Values(kind, capacity, watts));
    }

    public String kind() {
        return values.kind;
    }

    public long capacity() {
        return values.capacity;
    }

    public long watts() {
        return values.watts;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof StoreType type && type.values.equals(values);
    }

    @Override
    public int hashCode() {
        return values.hashCode();
    }

    @Override
    public String toString() {
        return "StoreType" + values;
    }
}
