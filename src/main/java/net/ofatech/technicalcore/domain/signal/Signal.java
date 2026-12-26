package net.ofatech.technicalcore.domain.signal;

/** What a switch says. {@link #UNKNOWN} covers every reason it cannot count: a machine that waits for it pauses. */
public enum Signal {
    ON,
    OFF,
    UNKNOWN
}
