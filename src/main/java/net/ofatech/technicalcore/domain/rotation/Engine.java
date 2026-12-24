package net.ofatech.technicalcore.domain.rotation;

import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * What an engine can do.
 *
 * @param direction 1 or -1, the way it turns along the positive direction of its axis
 * @param ratedForce the most joules per turn it can ever give
 * @param topSpeed turns per minute; above this it gives nothing
 */
public record Engine(int direction, long ratedForce, int topSpeed) {

    /** The most joules per turn of one block. */
    public static final long MAX_FORCE = 1_000_000;

    public Engine {
        if (direction != 1 && direction != -1) {
            throw new DomainException("direction must be 1 or -1, not " + direction);
        }
        Guard.inRange(ratedForce, 1, MAX_FORCE, "ratedForce");
        Guard.inRange(topSpeed, 1, LineSpeed.MAX_RPM, "topSpeed");
    }
}
