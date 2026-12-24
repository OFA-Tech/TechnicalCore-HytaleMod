package net.ofatech.technicalcore.domain.pipe;

/** A protection mod's answer to what pipes may touch. */
@FunctionalInterface
public interface PipeGuard {

    /**
     * Asked again on every move, on the thread of the block's world, so answer fast and never wait. Several worlds may
     * ask at the same time.
     *
     * @return false to keep the pipe away from the block; an error counts as false
     */
    boolean mayUse(PipeUse use);
}
