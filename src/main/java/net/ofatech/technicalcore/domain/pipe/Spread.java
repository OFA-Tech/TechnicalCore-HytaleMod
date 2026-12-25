package net.ofatech.technicalcore.domain.pipe;

/** How a pulling face shares what it moves among targets of the same priority. */
public enum Spread {
    /** In turn. */
    ROUND_ROBIN,
    /** The one fewest pipes away first. */
    NEAREST,
    /** The one most pipes away first. */
    FURTHEST
}
