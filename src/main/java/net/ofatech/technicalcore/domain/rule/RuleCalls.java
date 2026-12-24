package net.ofatech.technicalcore.domain.rule;

import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;

/** Calls the addon code of one block and notices when it is slow. It cannot end a call that never returns. */
public final class RuleCalls {

    private static final long SLOW_NANOS = 10_000_000;
    /** One slow call says nothing, because the server itself can pause. */
    private static final int SLOW_CALLS = 5;

    private final LongSupplier nanos;
    private int slow;

    /** @param nanos a clock that never goes back */
    public RuleCalls(LongSupplier nanos) {
        this.nanos = nanos;
    }

    /** Errors of the machine itself go on. Every other one, an endless recursion too, is the addon's. */
    public static void rethrowIfTheMachines(Throwable error) {
        if (error instanceof VirtualMachineError machine && !(machine instanceof StackOverflowError)) {
            throw machine;
        }
    }

    /** @return the answer, never null */
    public <T> T ask(Supplier<T> code) {
        long start = nanos.getAsLong();
        T answer;
        try {
            answer = code.get();
        } catch (Error e) {
            rethrowIfTheMachines(e);
            throw new IllegalStateException("The addon's code failed: " + e, e);
        }
        slow = nanos.getAsLong() - start > SLOW_NANOS ? slow + 1 : 0;
        if (slow == SLOW_CALLS) {
            slow = 0;
            throw new DomainException("Too slow: 5 calls in a row took more than 10 ms each");
        }
        return Guard.notNull(answer, "The answer of the addon");
    }
}
