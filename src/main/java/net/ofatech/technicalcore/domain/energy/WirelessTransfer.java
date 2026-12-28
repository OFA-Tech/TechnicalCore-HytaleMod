package net.ofatech.technicalcore.domain.energy;

/** One step of power going from the senders of a frequency to its receivers. All amounts are joules. */
public final class WirelessTransfer {

    private WirelessTransfer() {}

    public record Moved(long[] taken, long[] given) {}

    /**
     * @param buffers what each sender holds
     * @param rooms what each receiver can still take
     * @param lossPercent what is lost on the way, below 100; rounded up, so energy never grows
     */
    public static Moved plan(long[] buffers, long[] rooms, int lossPercent) {
        long held = total(buffers);
        long kept = 100 - lossPercent;
        long given = Math.min(Shares.multiplyDivide(held, kept, 100), total(rooms));
        // Rounded up, so the loss is never less than its share.
        long taken = Math.floorDiv(Math.addExact(Math.multiplyExact(given, 100), kept - 1), kept);
        return new Moved(Shares.split(taken, buffers), Shares.split(given, rooms));
    }

    private static long total(long[] amounts) {
        long total = 0;
        for (long amount : amounts) {
            total = Math.addExact(total, amount);
        }
        return total;
    }
}
