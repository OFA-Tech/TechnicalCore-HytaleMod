package net.ofatech.technicalcore.domain.signal;

import net.ofatech.technicalcore.domain.line.BlockPos;

/** When a machine runs, and by which switch. {@code switchAt} is its place in the world, or null for none. */
public record SignalSetting(Run run, BlockPos switchAt) {}
