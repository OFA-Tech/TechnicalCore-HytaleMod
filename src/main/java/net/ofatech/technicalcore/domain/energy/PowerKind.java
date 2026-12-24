package net.ofatech.technicalcore.domain.energy;

/** Ids of the kinds of power we ship. */
public final class PowerKind {

    /** Flows through cables. */
    public static final String ELECTRICITY = "technicalcore:electricity";

    /** Turns shafts. It has a force and a speed, and nothing stores it. */
    public static final String ROTATION = "technicalcore:rotation";

    private PowerKind() {}
}
