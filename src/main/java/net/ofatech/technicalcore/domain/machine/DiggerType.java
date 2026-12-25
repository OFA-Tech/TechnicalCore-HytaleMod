package net.ofatech.technicalcore.domain.machine;

import java.util.Optional;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.rule.DiggerRule;

/** A machine that breaks or places one block at a time, at most once a second. */
public final class DiggerType {

    public enum Action {
        BREAK,
        PLACE
    }

    private final Action action;
    private final String kind;
    private final long watts;
    private final long joules;
    private final DiggerRule rule;

    private DiggerType(Action action, String kind, long watts, long joules, DiggerRule rule) {
        this.action = action;
        this.kind = kind;
        this.watts = watts;
        this.joules = joules;
        this.rule = rule;
    }

    /**
     * @param kind the power it runs on: electricity or a kind of an addon
     * @param watts the most it takes
     * @param joules what one block costs
     */
    public static DiggerType of(Action action, String kind, long watts, long joules) {
        Guard.notNull(action, "action");
        Guard.notBlank(kind, "kind");
        Guard.inRange(watts, 1, Cable.MAX, "watts");
        Guard.inRange(joules, 1, Cable.MAX, "joules");
        if (PowerKind.HEAT.equals(kind) || PowerKind.ROTATION.equals(kind)) {
            throw new DomainException("Only electricity and the kinds of addons are used this way, not " + kind);
        }
        return new DiggerType(action, kind, watts, joules, null);
    }

    /** @return the same type, with code of an addon that picks where it works */
    public DiggerType rule(DiggerRule code) {
        Guard.notNull(code, "rule");
        return new DiggerType(action, kind, watts, joules, code);
    }

    public Action action() {
        return action;
    }

    public String kind() {
        return kind;
    }

    public long watts() {
        return watts;
    }

    public long joules() {
        return joules;
    }

    public Optional<DiggerRule> rule() {
        return Optional.ofNullable(rule);
    }
}
