package net.ofatech.technicalcore.domain.energy;

import net.ofatech.technicalcore.domain.line.BlockPos;

/**
 * What can be read about a line.
 *
 * @param stored joules it holds; more than {@code capacity} for a while after a cable was broken
 * @param watts the power of its weakest cable
 * @param weakest where that cable is
 * @param atLimit whether machines got less than they wanted in the last step because that cable carries no more
 * @param pausedBy the error that paused the line, or null
 */
public record LineStatus(
        long stored, long capacity, long watts, BlockPos weakest, boolean atLimit, Throwable pausedBy) {}
