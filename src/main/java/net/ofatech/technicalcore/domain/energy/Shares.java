package net.ofatech.technicalcore.domain.energy;

import java.math.BigInteger;
import net.ofatech.technicalcore.domain.guard.DomainException;

/** Splits whole joules without losing any. */
public final class Shares {

    private Shares() {}

    /**
     * Splits {@code total} in proportion to the weights. What is left after dividing goes one joule at a time in
     * order, so the parts always add up to the total. A weight of zero gets nothing.
     */
    public static long[] split(long total, long[] weights) {
        long sum = 0;
        for (long weight : weights) {
            sum = Math.addExact(sum, weight);
        }
        long[] parts = new long[weights.length];
        if (total == 0) {
            return parts;
        }
        if (sum == 0) {
            throw new DomainException(total + " joules have nowhere to go");
        }
        long left = total;
        for (int i = 0; i < weights.length; i++) {
            parts[i] = multiplyDivide(total, weights[i], sum);
            left -= parts[i];
        }
        for (int i = 0; left > 0; i++) {
            if (weights[i] > 0) {
                parts[i]++;
                left--;
            }
        }
        return parts;
    }

    /** {@code a * b / divisor}, rounded down, also when {@code a * b} does not fit in a long. */
    static long multiplyDivide(long a, long b, long divisor) {
        if (Math.multiplyHigh(a, b) == 0 && a * b >= 0) {
            return a * b / divisor;
        }
        return BigInteger.valueOf(a)
                .multiply(BigInteger.valueOf(b))
                .divide(BigInteger.valueOf(divisor))
                .longValueExact();
    }
}
