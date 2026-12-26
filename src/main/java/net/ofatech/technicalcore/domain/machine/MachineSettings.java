package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.signal.Run;

/**
 * What the wrench copies from a block. Never its owner, its private setting, its trusted list or its upgrades.
 *
 * @param from where it was copied; a switch is only used again in the same world
 * @param closed the closed faces, or null if the faces of that block cannot be closed
 * @param run when the machine runs, or null if the block is no machine
 * @param switchAt the place of its switch, or null
 */
public record MachineSettings(
        BlockAddress from, Set<Face> closed, List<Readout.Channel> sides, Run run, BlockPos switchAt) {}
