package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.rule.UserRule;

/** A block of an addon that uses the power of its lines for something of its own. */
public final class UserType {

    private final String kind;
    private final long watts;
    private final UserRule rule;

    private UserType(String kind, long watts, UserRule rule) {
        this.kind = kind;
        this.watts = watts;
        this.rule = rule;
    }

    /**
     * @param kind electricity or a kind that an addon added
     * @param watts the most power it takes
     */
    public static UserType of(String kind, long watts, UserRule rule) {
        Guard.notBlank(kind, "kind");
        Guard.inRange(watts, 1, Cable.MAX, "watts");
        Guard.notNull(rule, "rule");
        if (PowerKind.HEAT.equals(kind) || PowerKind.ROTATION.equals(kind)) {
            throw new DomainException("Only electricity and the kinds of addons are used this way, not " + kind);
        }
        return new UserType(kind, watts, rule);
    }

    public String kind() {
        return kind;
    }

    public long watts() {
        return watts;
    }

    public UserRule rule() {
        return rule;
    }
}
