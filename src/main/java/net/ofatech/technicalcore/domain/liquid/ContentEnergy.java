package net.ofatech.technicalcore.domain.liquid;

import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * The energy one counted unit of a content carries, such as one gram of steam. Every block of ours uses this value on
 * both sides, and the first one read for a content stays until the server stops.
 */
public final class ContentEnergy {
    private final long joules;

    private ContentEnergy(long joules) {
        Guard.inRange(joules, 1, 1_000_000, "joules");
        this.joules = joules;
    }

    public static ContentEnergy of(long joulesPerUnit) {
        return new ContentEnergy(joulesPerUnit);
    }

    public long joules() {
        return joules;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ContentEnergy energy && energy.joules == joules;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(joules);
    }

    @Override
    public String toString() {
        return "ContentEnergy[" + joules + "]";
    }
}
