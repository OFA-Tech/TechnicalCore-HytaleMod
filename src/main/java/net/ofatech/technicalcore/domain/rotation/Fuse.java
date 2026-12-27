package net.ofatech.technicalcore.domain.rotation;

import net.ofatech.technicalcore.domain.line.Face;

/** A closed fuse in a shaft line. */
public interface Fuse {

    /**
     * The fuse opens now and joins only on one face from here on. Told once.
     *
     * @param kept the face that stays joined
     * @param load joules per turn the line needed
     * @param force joules per turn the engines gave
     */
    void open(Face kept, long load, long force);
}
