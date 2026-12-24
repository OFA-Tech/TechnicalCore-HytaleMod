package net.ofatech.technicalcore.domain.energy;

import java.util.List;

/**
 * The result of one step of a heat line, in the order of its {@link HeatLoad}.
 *
 * @param stored joules in the line after the step
 * @param delivered joules each user gets
 * @param taken joules each source gives
 * @param lost joules that went into the air
 * @param atLimit whether users got less than they wanted because the weakest pipe carries no more
 */
public record HeatFlow(long stored, List<Long> delivered, List<Long> taken, long lost, boolean atLimit) {}
