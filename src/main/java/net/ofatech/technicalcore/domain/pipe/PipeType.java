package net.ofatech.technicalcore.domain.pipe;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.guard.Guard;

/** How much of each kind of content a pipe moves. A kind it does not name does not move through it. */
public final class PipeType {
    private final Map<String, Integer> perSecond;

    private PipeType(Map<String, Integer> perSecond) {
        this.perSecond = Map.copyOf(perSecond);
    }

    /** @param perSecond items, millilitres or grams, whatever the kind counts */
    public static PipeType carrying(String kind, int perSecond) {
        return new PipeType(Map.of()).and(kind, perSecond);
    }

    public PipeType and(String kind, int amountPerSecond) {
        Guard.notBlank(kind, "kind");
        Guard.inRange(amountPerSecond, 1, Integer.MAX_VALUE, "perSecond");
        Map<String, Integer> more = new HashMap<>(perSecond);
        more.put(kind, amountPerSecond);
        return new PipeType(more);
    }

    /** @return the kinds that move through the pipe */
    public Set<String> cargoes() {
        return perSecond.keySet();
    }

    /** @return 0 if this kind does not move through the pipe */
    public int perSecond(String kind) {
        return perSecond.getOrDefault(kind, 0);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PipeType type && type.perSecond.equals(perSecond);
    }

    @Override
    public int hashCode() {
        return perSecond.hashCode();
    }

    @Override
    public String toString() {
        return "PipeType" + perSecond;
    }
}
