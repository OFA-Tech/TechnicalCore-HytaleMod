package net.ofatech.technicalcore.domain.energy;

import net.ofatech.technicalcore.domain.guard.Guard;

/** A kind of power that lines carry. Ours have only an id; an addon adds its own to the list of power kinds. */
public final class PowerKind {

    /** Flows through cables. */
    public static final String ELECTRICITY = "technicalcore:electricity";

    /** Flows through heat pipes. A line of it has a temperature and loses heat to the air. */
    public static final String HEAT = "technicalcore:heat";

    /** Turns shafts. It has a force and a speed, and nothing stores it. */
    public static final String ROTATION = "technicalcore:rotation";

    private final String name;
    private final String unit;
    private final LineRule rule;

    private PowerKind(String name, String unit, LineRule rule) {
        this.name = name;
        this.unit = unit;
        this.rule = rule;
    }

    /** A new kind that is shared like electricity. Inside it is always joules; the unit is what screens show. */
    public static PowerKind of(String name, String unit) {
        Guard.notBlank(name, "name");
        Guard.notBlank(unit, "unit");
        return new PowerKind(name, unit, LineRule.likeElectricity());
    }

    public PowerKind rule(LineRule own) {
        Guard.notNull(own, "rule");
        return new PowerKind(name, unit, own);
    }

    public String name() {
        return name;
    }

    public String unit() {
        return unit;
    }

    public LineRule rule() {
        return rule;
    }
}
