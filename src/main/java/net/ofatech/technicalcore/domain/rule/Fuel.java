package net.ofatech.technicalcore.domain.rule;

import net.ofatech.technicalcore.domain.guard.Guard;

/** What a burning source uses up next, and how many joules that makes. */
public final class Fuel {

    private static final long MOST_JOULES = 1_000_000_000_000L;

    private final String item;
    private final long joules;

    private Fuel(String item, long joules) {
        Guard.notBlank(item, "item");
        Guard.inRange(joules, 1, MOST_JOULES, "joules");
        this.item = item;
        this.joules = joules;
    }

    /** One item out of the block's input slots. */
    public static Fuel item(String item, long joules) {
        return new Fuel(item, joules);
    }

    public String item() {
        return item;
    }

    public long joules() {
        return joules;
    }
}
