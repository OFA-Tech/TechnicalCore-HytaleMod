package net.ofatech.technicalcore.domain.pipe;

import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.model.PlayerId;

/**
 * A pipe wants to take something out of a block, or put something in.
 *
 * @param owner whose pipe it is, or null if nobody knows
 * @param block the block beside the pipe. On something that moves, the position is the one on that thing.
 */
public record PipeUse(PlayerId owner, BlockAddress block) {}
