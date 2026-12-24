package net.ofatech.technicalcore.domain.pipe;

import net.ofatech.technicalcore.domain.guard.Guard;

/** @param filter only used while the face pulls or pushes, but kept in the other modes */
public record PipeFace(FaceMode mode, Filter filter) {

    /** How every face of a new pipe starts. */
    public static final PipeFace CONNECT = new PipeFace(FaceMode.CONNECT, Filter.NONE);

    public PipeFace {
        Guard.notNull(mode, "mode");
        Guard.notNull(filter, "filter");
    }

    /** @return the same face in the mode after this one; after the last comes the first */
    public PipeFace next() {
        FaceMode[] modes = FaceMode.values();
        return new PipeFace(modes[(mode.ordinal() + 1) % modes.length], filter);
    }
}
