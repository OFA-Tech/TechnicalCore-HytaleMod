package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;

/** One block of a line that carries power, for example a cable. */
public final class LineType {

    private record Values(String kind, long capacity, long watts, long milliwattsLost) {}

    private final Values values;

    private LineType(Values values) {
        Guard.notBlank(values.kind, "kind");
        Guard.inRange(values.capacity, 1, Cable.MAX, "capacity");
        Guard.inRange(values.watts, 1, Cable.MAX, "watts");
        if (values.milliwattsLost != 0 && !PowerKind.HEAT.equals(values.kind)) {
            throw new DomainException("Only a line of heat loses it to the air");
        }
        // Checks the loss as the line will.
        new Cable(values.capacity, values.watts, values.milliwattsLost);
        this.values = values;
    }

    /**
     * @param kind id of the kind of power
     * @param capacity joules it holds; for heat, the joules that make it one degree warmer
     * @param watts power it carries
     */
    public static LineType of(String kind, long capacity, long watts) {
        return new LineType(new Values(kind, capacity, watts, 0));
    }

    /** @param milliwatts what one block loses to the air for each degree it is warmer; only for heat */
    public LineType loses(long milliwatts) {
        return new LineType(new Values(values.kind, values.capacity, values.watts, milliwatts));
    }

    public long milliwattsLost() {
        return values.milliwattsLost;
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
        return other instanceof LineType type && type.values.equals(values);
    }

    @Override
    public int hashCode() {
        return values.hashCode();
    }

    @Override
    public String toString() {
        return "LineType" + values;
    }
}
