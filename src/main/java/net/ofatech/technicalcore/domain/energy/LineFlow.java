package net.ofatech.technicalcore.domain.energy;

import java.util.List;

/**
 * The result of one step of a line, in the order of its {@link LineLoad}.
 *
 * @param stored joules in the line after the step
 * @param delivered joules each machine gets
 * @param taken joules each generator gives
 * @param batteryChanges joules each battery gains, or loses if negative
 * @param atLimit whether machines got less than they wanted because the weakest cable carries no more
 */
public record LineFlow(
        long stored, List<Long> delivered, List<Long> taken, List<Long> batteryChanges, boolean atLimit) {}
