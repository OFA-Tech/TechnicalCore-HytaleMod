package net.ofatech.technicalcore.domain.event;

import net.ofatech.technicalcore.domain.machine.BlockAddress;

/** A machine put the results of its job into its output slots. */
public record JobFinished(BlockAddress at, String type) implements BlockEvent {}
