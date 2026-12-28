package net.ofatech.technicalcore.domain.machine;

/** What a block of ours does. Block asset files and saved worlds contain these names, so they never change. */
public enum BlockKind {
    LINE,
    STORE,
    SOURCE,
    MACHINE,
    SHAFT,
    SMALL_GEAR,
    LARGE_GEAR,
    GEARBOX,
    CONVERTER,
    PIPE,
    TANK,
    USER,
    DIGGER,

    /** A switch, or a block of an addon that gives a signal. */
    SIGNAL,

    /** A block that pulls dropped items nearby into its own slots, with no power. */
    COLLECTOR,

    /** A block that moves items from touching chests to nearby chests holding the same item, with no power. */
    SORTER,
    /** Takes power from its cable and sends it over a ControlCore frequency. */
    SENDER,
    /** Gives the power sent over its frequency to its cable. */
    RECEIVER,
    BIG_TANK,
    BIG_TANK_CASING,

    /** A shaft that opens when its line stays overloaded. */
    FUSE;

    /** @return whether a ControlCore frequency is chosen for it on its page */
    public boolean tuned() {
        return this == SIGNAL || this == SENDER || this == RECEIVER;
    }
}
