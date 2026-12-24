package net.ofatech.technicalcore.domain.energy;

import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * A short piece of time. Consecutive steps hand out every joule of a power, also when one step is too short for a whole
 * joule.
 *
 * @param from where in its second the step starts, in milliseconds
 * @param millis how long it takes
 */
public record Step(int from, int millis) {

    public Step {
        Guard.inRange(from, 0, 999, "from");
        Guard.inRange(millis, 1, 60_000, "millis");
    }

    public static Step first(int millis) {
        return new Step(0, millis);
    }

    /** @return the step that follows this one */
    public Step next(int nextMillis) {
        return new Step((from + millis) % 1_000, nextMillis);
    }

    /** @return the energy this power makes in this step */
    public long joules(long watts) {
        return Shares.multiplyDivide(watts, from + millis, 1_000) - Shares.multiplyDivide(watts, from, 1_000);
    }
}
