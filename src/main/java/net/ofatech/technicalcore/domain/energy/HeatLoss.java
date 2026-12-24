package net.ofatech.technicalcore.domain.energy;

/**
 * What a warm line gives to the air in one step.
 *
 * @param rest millionths of a joule for the next step
 */
public record HeatLoss(long joules, long rest) {

    private static final long MILLIONTHS = 1_000_000;

    /**
     * @param stored joules above the temperature of the air
     * @param perDegree joules that make the line one degree warmer
     * @param milliwatts what the line loses for each degree
     * @param rest what the step before left over
     */
    public static HeatLoss of(long stored, long perDegree, long milliwatts, int millis, long rest) {
        long lost = Math.addExact(
                Shares.multiplyDivide(stored, Math.multiplyExact(milliwatts, (long) millis), perDegree), rest);
        return new HeatLoss(Math.min(stored, lost / MILLIONTHS), lost % MILLIONTHS);
    }
}
