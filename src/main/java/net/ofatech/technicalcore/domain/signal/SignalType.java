package net.ofatech.technicalcore.domain.signal;

import java.util.Optional;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.rule.SignalRule;

/** A block that gives a signal. Without a rule, the block is on while its state is {@code On}, as our switch. */
public final class SignalType {

    private final SignalRule rule;

    private SignalType(SignalRule rule) {
        this.rule = rule;
    }

    public static SignalType of() {
        return new SignalType(null);
    }

    /** @return the same type, with code of an addon that answers instead of the block's state */
    public SignalType rule(SignalRule code) {
        Guard.notNull(code, "rule");
        return new SignalType(code);
    }

    public Optional<SignalRule> rule() {
        return Optional.ofNullable(rule);
    }
}
