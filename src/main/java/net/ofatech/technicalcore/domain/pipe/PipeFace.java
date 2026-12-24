package net.ofatech.technicalcore.domain.pipe;

import java.util.List;
import java.util.Objects;
import net.ofatech.technicalcore.domain.guard.Guard;

/** How one side of a pipe is set. */
public final class PipeFace {
    /** How every face of a new pipe starts. */
    public static final PipeFace CONNECT = new PipeFace(FaceMode.CONNECT, Filter.NONE);

    private final FaceMode mode;
    private final Filter filter;

    private PipeFace(FaceMode mode, Filter filter) {
        Guard.notNull(mode, "mode");
        Guard.notNull(filter, "filter");
        this.mode = mode;
        this.filter = filter;
    }

    /**
     * @param filter only used while the face pulls or pushes, but kept in the other modes
     */
    public static PipeFace of(FaceMode mode, Filter filter) {
        return new PipeFace(mode, filter);
    }

    public FaceMode mode() {
        return mode;
    }

    public Filter filter() {
        return filter;
    }

    /** @return the same face in the mode after this one; after the last comes the first */
    public PipeFace next() {
        FaceMode[] modes = FaceMode.values();
        return new PipeFace(modes[(mode.ordinal() + 1) % modes.length], filter);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PipeFace type && type.mode == mode && type.filter.equals(filter);
    }

    @Override
    public int hashCode() {
        return Objects.hash(mode, filter);
    }

    @Override
    public String toString() {
        return "PipeFace" + List.of(mode, filter);
    }
}
