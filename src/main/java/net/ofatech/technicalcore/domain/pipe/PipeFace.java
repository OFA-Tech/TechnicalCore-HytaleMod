package net.ofatech.technicalcore.domain.pipe;

import java.util.List;
import java.util.Objects;
import net.ofatech.technicalcore.domain.guard.Guard;

/** How one side of a pipe is set. */
public final class PipeFace {
    public static final int MAX_PRIORITY = 9;

    /** How every face of a new pipe starts. */
    public static final PipeFace CONNECT = new PipeFace(FaceMode.CONNECT, Filter.NONE, 0, Spread.ROUND_ROBIN);

    private final FaceMode mode;
    private final Filter filter;
    private final int priority;
    private final Spread spread;

    private PipeFace(FaceMode mode, Filter filter, int priority, Spread spread) {
        Guard.notNull(mode, "mode");
        Guard.notNull(filter, "filter");
        Guard.inRange(priority, -MAX_PRIORITY, MAX_PRIORITY, "priority");
        Guard.notNull(spread, "spread");
        this.mode = mode;
        this.filter = filter;
        this.priority = priority;
        this.spread = spread;
    }

    /**
     * @param filter only used while the face pulls or pushes, but kept in the other modes
     */
    public static PipeFace of(FaceMode mode, Filter filter) {
        return new PipeFace(mode, filter, 0, Spread.ROUND_ROBIN);
    }

    public FaceMode mode() {
        return mode;
    }

    public Filter filter() {
        return filter;
    }

    /** A pushing face with a higher number is filled first. */
    public int priority() {
        return priority;
    }

    /** How a pulling face shares among its targets. */
    public Spread spread() {
        return spread;
    }

    public PipeFace withFilter(Filter other) {
        return new PipeFace(mode, other, priority, spread);
    }

    public PipeFace withPriority(int other) {
        return new PipeFace(mode, filter, other, spread);
    }

    public PipeFace withSpread(Spread other) {
        return new PipeFace(mode, filter, priority, other);
    }

    /** @return the same face in the mode after this one; after the last comes the first */
    public PipeFace next() {
        FaceMode[] modes = FaceMode.values();
        return new PipeFace(modes[(mode.ordinal() + 1) % modes.length], filter, priority, spread);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PipeFace type
                && type.mode == mode
                && type.filter.equals(filter)
                && type.priority == priority
                && type.spread == spread;
    }

    @Override
    public int hashCode() {
        return Objects.hash(mode, filter, priority, spread);
    }

    @Override
    public String toString() {
        return "PipeFace" + List.of(mode, filter, priority, spread);
    }
}
