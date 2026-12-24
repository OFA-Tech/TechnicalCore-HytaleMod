package net.ofatech.technicalcore.domain.machine;

/** What a machine did in its last step, or why it did nothing. */
public enum MachineState {
    /** There is nothing to make. */
    IDLE,
    WORKING,
    FINISHED,
    NO_POWER,
    OUTPUT_FULL,
    /** The addon that adds this machine is not installed. */
    TYPE_MISSING,
    BROKEN
}
