package net.ofatech.technicalcore.domain.rule;

import net.ofatech.technicalcore.domain.signal.Signal;

/**
 * Decides what a signal block of an addon says. It runs on the thread of the block's world, when a machine that listens
 * to it asks, about every 10 seconds, so it must keep nothing and change nothing. If it throws, answers null or is slow
 * five times in a row, the answer is {@link Signal#UNKNOWN}.
 */
@FunctionalInterface
public interface SignalRule {

    Signal signal(BlockView view);
}
