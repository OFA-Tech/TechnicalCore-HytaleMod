package net.ofatech.technicalcore.domain.machine;

/** What of the copied settings the block could not take. Each value is true if that was left. */
public record Pasted(boolean faces, boolean sides, boolean run, boolean switchLink) {}
