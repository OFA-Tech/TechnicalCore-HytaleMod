package net.ofatech.technicalcore.application.machine;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Access;

/**
 * What can be shown about one block. Screens, commands and later goggles all use this.
 *
 * @param type id of its entry in the addon lists
 * @param closed the faces that connect to no cable
 * @param energy joules in it; for a cable, in its whole line
 * @param watts the power it works with; for a cable, the limit of its line
 * @param paidJoules how much of the current job is done
 * @param jobJoules what the current job costs, or 0 without a job
 * @param tier from 1, or 0 if it has no tiers
 * @param nextPrice what the next tier costs by item id, empty at the highest tier
 * @param upgrades item ids of the upgrades inside
 */
public record Readout(
        PlacedBlocks.Kind kind,
        String type,
        Access access,
        Set<Face> closed,
        State state,
        long energy,
        long capacity,
        long watts,
        long paidJoules,
        long jobJoules,
        int tier,
        Map<String, Integer> nextPrice,
        List<String> upgrades,
        int upgradeSlots) {

    public enum State {
        READY,
        IDLE,
        WORKING,
        NO_POWER,
        OUTPUT_FULL,
        BURNING,
        NO_FUEL,
        FULL,
        /** Machines on the line want more than its weakest cable carries, so they run slower. */
        AT_LIMIT,
        /** The addon that adds this block is not installed. */
        TYPE_MISSING,
        /** What it saved cannot be read, so it is kept untouched. */
        UNREADABLE,
        /** An error stopped it. It can be resumed. */
        FAILED;

        public boolean isProblem() {
            return this == AT_LIMIT || this == TYPE_MISSING || this == UNREADABLE || this == FAILED;
        }
    }

    static Readout simple(
            PlacedBlocks.Kind kind,
            String type,
            Access access,
            Set<Face> closed,
            State state,
            long energy,
            long capacity,
            long watts) {
        return new Readout(kind, type, access, closed, state, energy, capacity, watts, 0, 0, 0, Map.of(), List.of(), 0);
    }

    Readout withState(State other) {
        return new Readout(
                kind,
                type,
                access,
                closed,
                other,
                energy,
                capacity,
                watts,
                paidJoules,
                jobJoules,
                tier,
                nextPrice,
                upgrades,
                upgradeSlots);
    }
}
