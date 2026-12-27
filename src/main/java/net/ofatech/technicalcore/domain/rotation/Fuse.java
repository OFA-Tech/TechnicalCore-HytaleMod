package net.ofatech.technicalcore.domain.rotation;

import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;

/** A closed fuse in a shaft line. */
public interface Fuse {

    /**
     * @return whether the block at the position can be looked at. An engine in one that cannot would be missed and the
     *     line would only seem overloaded.
     */
    boolean loaded(BlockPos pos);

    /**
     * The fuse opens now and joins only on one face from here on. Told once.
     *
     * @param kept the face that stays joined
     * @param load joules per turn the line needed
     * @param force joules per turn the engines gave
     */
    void open(Face kept, long load, long force);
}
