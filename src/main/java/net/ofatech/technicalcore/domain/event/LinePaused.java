package net.ofatech.technicalcore.domain.event;

import net.ofatech.technicalcore.domain.machine.BlockAddress;

/** An error paused a line until it is resumed or changed. {@code at} is the same cable the admin page names. */
public record LinePaused(BlockAddress at, String type, String reason) implements BlockEvent {}
