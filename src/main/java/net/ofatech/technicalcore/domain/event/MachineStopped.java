package net.ofatech.technicalcore.domain.event;

import net.ofatech.technicalcore.domain.machine.BlockAddress;

/** An error stopped a machine or generator until an admin resumes it. Waiting for power or items is no error. */
public record MachineStopped(BlockAddress at, String type, String reason) implements BlockEvent {}
