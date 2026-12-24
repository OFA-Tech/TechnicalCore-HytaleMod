package net.ofatech.technicalcore.domain.rotation;

import java.util.List;
import net.ofatech.technicalcore.domain.line.BlockPos;

/**
 * How a line turns, or why it does not. Speed and forces are those of the slowest part of the line.
 *
 * @param speed in units of {@link #ONE_RPM}, 0 if it stands still
 * @param direction 1 or -1 for the first part of the line in position order: the way its strongest side turns it, also
 *     while it stands still; 0 if no side is the strongest
 * @param force joules per turn of the engines that help
 * @param load joules per turn of everything that is driven
 * @param at the blocks to look at when they are the reason it stands still
 */
public record LineSpeed(State state, long speed, int direction, long force, long load, List<BlockPos> at) {

    public enum State {
        TURNING,
        /** No engine runs. */
        NO_FORCE,
        /** The engines cannot carry the load at any speed. */
        OVERLOADED,
        /** Engines of exactly the same force turn against each other. */
        TIED,
        /** Every speed would turn a part faster than allowed. */
        TOO_FAST,
        /** Gears in a loop would have to turn at two speeds at once. */
        GEARS_CONTRADICT,
        /** The fastest and the slowest part are too many doublings apart. */
        GEARS_TOO_FAR
    }

    /** How often a speed can be halved and still be exact. */
    static final int MAX_DOUBLINGS = 20;

    /** One turn per minute. */
    public static final long ONE_RPM = 1L << MAX_DOUBLINGS;

    /** The most turns per minute of any part. */
    public static final int MAX_RPM = 1_000;

    static LineSpeed still(State state, int direction, long force, long load, List<BlockPos> at) {
        return new LineSpeed(state, 0, direction, force, load, at);
    }

    /** @return the speed in turns per minute with one decimal, for the screen */
    public static String text(long speed) {
        long tenths = Math.abs(tenths(speed));
        if (tenths == 0 && speed != 0) {
            return "< 0.1";
        }
        return (speed < 0 ? "-" : "") + tenths / 10 + "." + tenths % 10;
    }

    /** @return the speed in tenths of a turn per minute, rounded */
    public static long tenths(long speed) {
        long rounded = (Math.abs(speed) * 10 + ONE_RPM / 2) / ONE_RPM;
        return speed < 0 ? -rounded : rounded;
    }
}
