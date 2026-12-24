package net.ofatech.technicalcore.domain.event;

import net.ofatech.technicalcore.domain.machine.BlockAddress;

/** A machine took its ingredients and began to work. */
public record JobStarted(BlockAddress at, String type) implements BlockEvent {}
