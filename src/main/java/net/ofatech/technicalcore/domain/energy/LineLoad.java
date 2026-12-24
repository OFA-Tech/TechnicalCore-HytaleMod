package net.ofatech.technicalcore.domain.energy;

import java.util.Arrays;
import java.util.List;
import java.util.function.ToLongFunction;
import net.ofatech.technicalcore.domain.guard.DomainException;

/**
 * Everything attached to a line for one step, in joules.
 *
 * @param demands what each machine wants
 * @param offers what each generator can give
 */
public record LineLoad(List<Long> demands, List<Long> offers, List<Battery> batteries) {

    /** @param perStep the most it takes or gives in this step */
    public record Battery(long stored, long capacity, long perStep) {

        public Battery {
            if (stored < 0 || capacity < stored || perStep < 0) {
                throw new DomainException("Impossible battery: " + stored + " of " + capacity + ", " + perStep);
            }
        }
    }

    public LineLoad {
        demands = List.copyOf(demands);
        offers = List.copyOf(offers);
        batteries = List.copyOf(batteries);
        if (demands.stream().anyMatch(joules -> joules < 0) || offers.stream().anyMatch(joules -> joules < 0)) {
            throw new DomainException("Demands and offers cannot be negative");
        }
    }

    /**
     * Calculates one step without changing anything: machines take, generators fill, then batteries take what is left
     * over or give what is missing.
     *
     * @param limit the most the line carries in this step, counted once for what goes in and once for what goes out
     */
    LineFlow plan(long stored, long capacity, long limit) {
        long[] wanted = amounts(demands, Long::longValue);
        long[] offered = amounts(offers, Long::longValue);
        long wantedSum = sum(wanted);
        long offeredSum = sum(offered);

        long out = Math.min(wantedSum, limit);
        long fromLine = Math.min(out, stored);
        long[] canGive = amounts(batteries, battery -> Math.min(battery.stored(), battery.perStep()));
        long fromBatteries = Math.min(out - fromLine, sum(canGive));

        long in = Math.min(offeredSum, limit);
        long intoLine = Math.min(in, Math.max(0, capacity - (stored - fromLine)));
        long[] canTake =
                amounts(batteries, battery -> Math.min(battery.capacity() - battery.stored(), battery.perStep()));
        long intoBatteries = fromBatteries > 0 ? 0 : Math.min(in - intoLine, sum(canTake));

        long[] given = Shares.split(fromBatteries, canGive);
        long[] charged = Shares.split(intoBatteries, canTake);
        long[] changes = new long[charged.length];
        Arrays.setAll(changes, i -> charged[i] - given[i]);
        return new LineFlow(
                stored - fromLine + intoLine,
                list(Shares.split(fromLine + fromBatteries, wanted)),
                list(Shares.split(intoLine + intoBatteries, offered)),
                list(changes),
                wantedSum > limit && fromLine + fromBatteries == limit);
    }

    private static <T> long[] amounts(List<T> of, ToLongFunction<T> amount) {
        return of.stream().mapToLong(amount).toArray();
    }

    private static long sum(long[] amounts) {
        long sum = 0;
        for (long amount : amounts) {
            sum = Math.addExact(sum, amount);
        }
        return sum;
    }

    private static List<Long> list(long[] amounts) {
        return Arrays.stream(amounts).boxed().toList();
    }
}
