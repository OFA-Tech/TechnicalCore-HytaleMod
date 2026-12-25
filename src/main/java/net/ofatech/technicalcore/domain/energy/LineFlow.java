package net.ofatech.technicalcore.domain.energy;

import java.util.List;

/**
 * The result of one step of a line, in the order of its {@link Load}.
 *
 * @param stored joules in the line after the step
 * @param delivered joules each machine gets
 * @param taken joules each generator gives
 * @param batteryChanges joules each battery gains, or loses if negative
 * @param lost joules that went into the air
 * @param atLimit whether machines got less than they wanted because the weakest cable carries no more
 */
public record LineFlow(
        long stored, List<Long> delivered, List<Long> taken, List<Long> batteryChanges, long lost, boolean atLimit) {

    /** Copied, so that what gets checked is what gets carried out, whatever the rule's lists do later. */
    public LineFlow {
        delivered = List.copyOf(delivered);
        taken = List.copyOf(taken);
        batteryChanges = List.copyOf(batteryChanges);
    }
}
