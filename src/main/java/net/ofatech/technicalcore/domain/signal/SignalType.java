package net.ofatech.technicalcore.domain.signal;

import java.util.Optional;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.rule.SignalRule;

/** A block that gives a signal by its block state, an addon rule or by watching stock. */
public final class SignalType {

    private final SignalRule rule;
    private final boolean stock;

    private SignalType(SignalRule rule, boolean stock) {
        this.rule = rule;
        this.stock = stock;
    }

    public static SignalType of() {
        return new SignalType(null, false);
    }

    /** A stock sensor with the usual stock controls on the machine page. Its On state shows the live signal. */
    public static SignalType stockSensor() {
        return new SignalType(null, true);
    }

    public boolean watchesStock() {
        return stock;
    }

    /** @return a signal type whose signal is answered by addon code */
    public SignalType rule(SignalRule code) {
        Guard.notNull(code, "rule");
        return new SignalType(code, false);
    }

    public Optional<SignalRule> rule() {
        return Optional.ofNullable(rule);
    }
}
