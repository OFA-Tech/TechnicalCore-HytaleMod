package net.ofatech.technicalcore.application.machine;

import net.ofatech.technicalcore.domain.line.BlockPos;

/**
 * Something an admin should look at.
 *
 * @param pos the block; for a line, one of its cables
 * @param type id of the block's entry in the addon lists
 * @param detail the error that stopped it, or empty
 */
public record Problem(BlockPos pos, String type, Readout.State state, String detail) {}
