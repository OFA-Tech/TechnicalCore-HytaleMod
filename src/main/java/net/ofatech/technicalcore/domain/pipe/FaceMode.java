package net.ofatech.technicalcore.domain.pipe;

/** What one face of a pipe does. */
public enum FaceMode {
    /** Joins a pipe beside it and leaves every other block alone. */
    CONNECT,
    /** Takes out of the block beside it. */
    PULL,
    /** Puts into the block beside it. */
    PUSH,
    CLOSED
}
