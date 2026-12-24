package net.ofatech.technicalcore.domain.rotation;

import net.ofatech.technicalcore.domain.energy.Device;

/** The part of an engine that gives energy to its line. */
public interface Motor extends Device {

    /**
     * Only reads: it is asked at any time and any number of times.
     *
     * @return joules per turn it gives now, 0 if it does not run, and never more than its rated force
     */
    long force();

    /** @return whether a player turns it. Its line then reads each change of its force at once. */
    default boolean byHand() {
        return false;
    }
}
