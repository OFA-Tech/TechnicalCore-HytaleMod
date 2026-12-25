package net.ofatech.technicalcore.application.machine;

import java.util.Optional;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.Fuel;
import net.ofatech.technicalcore.domain.rule.RuleCalls;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.domain.rule.SourceRule;

/** The fire of a source whose addon says what it burns. Its share slows the fire down, so no fuel is wasted. */
final class Burner {

    private final SourceRule rule;
    private final long watts;
    private final AskedShare share;
    private final Supplier<BlockView> view;
    private final BlockHost<?> host;
    private final RuleCalls calls;
    private final int millisBetweenCalls;
    /** Thousandths of a millisecond that the share has not burnt yet. */
    private long rest;

    private int untilNext;

    Burner(
            SourceRule rule,
            long watts,
            int millisBetweenCalls,
            Supplier<BlockView> view,
            BlockHost<?> host,
            LongSupplier nanos) {
        this.rule = rule;
        this.watts = watts;
        this.millisBetweenCalls = millisBetweenCalls;
        this.view = view;
        this.host = host;
        share = new AskedShare(rule::share, view, millisBetweenCalls, nanos);
        calls = new RuleCalls(nanos);
    }

    Share last() {
        return share.last();
    }

    /** @return for how long of these milliseconds the fire burns */
    long step(int millis) {
        share.step(millis);
        untilNext = Math.max(0, untilNext - millis);
        long thousandths = (long) millis * share.last().thousandths() + rest;
        rest = thousandths % 1_000;
        return thousandths / 1_000;
    }

    /** @return the burn time of the next fuel, which is used up, or 0 if there is none */
    long nextFuel() {
        if (untilNext > 0) {
            return 0;
        }
        // Set first, so a rule that fails or has nothing is not asked again at once.
        untilNext = millisBetweenCalls;
        BlockView now = view.get();
        Optional<Fuel> next;
        try {
            next = calls.ask(() -> rule.nextFuel(now));
        } finally {
            CallSurroundings.end(now);
        }
        if (next.isEmpty()) {
            return 0;
        }
        long burn = next.get().joules() * 1_000 / watts;
        if (burn < 1_000) {
            throw new DomainException("A fuel must burn for at least a second");
        }
        if (!host.useItem(next.get().item())) {
            return 0;
        }
        untilNext = 0;
        return burn;
    }
}
