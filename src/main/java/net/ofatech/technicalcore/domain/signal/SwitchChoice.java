package net.ofatech.technicalcore.domain.signal;

import net.ofatech.technicalcore.domain.line.BlockPos;

/** A switch a machine could take, and its block type. */
public record SwitchChoice(BlockPos at, String type) {}
