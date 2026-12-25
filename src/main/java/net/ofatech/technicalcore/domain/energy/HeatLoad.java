package net.ofatech.technicalcore.domain.energy;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import net.ofatech.technicalcore.domain.guard.DomainException;

/** Everything attached to a heat line for one step. A line stores its heat as joules above the temperature of the air. */
public record HeatLoad(List<Side> users, List<Side> sources) {

    /** Degrees Celsius of the air. */
    public static final int AIR = 20;

    /**
     * @param joules what a user wants or a source can give
     * @param celsius a user takes heat only above it, a source gives heat only below it
     */
    public record Side(long joules, int celsius) {

        public Side {
            if (joules < 0) {
                throw new DomainException("An amount of heat cannot be negative: " + joules);
            }
        }

        private long heat(long perDegree) {
            return Math.multiplyExact(Math.max(0L, (long) celsius - AIR), perDegree);
        }
    }

    public HeatLoad {
        users = List.copyOf(users);
        sources = List.copyOf(sources);
    }

    /** @return the temperature of a line, rounded down */
    public static long celsius(long stored, long perDegree) {
        return AIR + stored / perDegree;
    }

    /** @return how full a temperature bar is, from 0 at the air to 1 at the top */
    public static float share(int celsius, int top) {
        if (top <= AIR) {
            return 0;
        }
        return Math.max(0, Math.min(1, (float) (celsius - AIR) / (top - AIR)));
    }

    /**
     * Calculates one step without changing anything: users take, the air takes, then sources fill. The user that needs
     * the hottest line and the coldest source come first, because the others can still act after them.
     *
     * @param perDegree joules that make the line one degree warmer
     * @param loss joules the air takes
     * @param limit the most the line carries in this step, counted once for what goes in and once for what goes out
     */
    LineFlow plan(long stored, long perDegree, long loss, long limit) {
        long[] delivered = new long[users.size()];
        long left = stored;
        long out = limit;
        for (int[] equal : groups(users, Comparator.reverseOrder())) {
            long above = Math.max(0, left - users.get(equal[0]).heat(perDegree));
            long moved = share(users, equal, Math.min(above, out), delivered);
            left -= moved;
            out -= moved;
        }
        boolean atLimit = out == 0
                && IntStream.range(0, delivered.length)
                        .anyMatch(i -> delivered[i] < users.get(i).joules());

        long lost = Math.min(loss, left);
        left -= lost;

        long[] taken = new long[sources.size()];
        long in = limit;
        for (int[] equal : groups(sources, Comparator.naturalOrder())) {
            long below = Math.max(0, sources.get(equal[0]).heat(perDegree) - left);
            long moved = share(sources, equal, Math.min(below, in), taken);
            left += moved;
            in -= moved;
        }
        return new LineFlow(left, list(delivered), list(taken), List.of(), lost, atLimit);
    }

    /** @return the places of those with the same temperature, one group for each temperature */
    private static List<int[]> groups(List<Side> sides, Comparator<Integer> order) {
        return sides.stream()
                .map(Side::celsius)
                .distinct()
                .sorted(order)
                .map(celsius -> IntStream.range(0, sides.size())
                        .filter(i -> sides.get(i).celsius() == celsius)
                        .toArray())
                .toList();
    }

    /** @return the joules that moved */
    private static long share(List<Side> sides, int[] equal, long most, long[] result) {
        long[] amounts =
                Arrays.stream(equal).mapToLong(i -> sides.get(i).joules()).toArray();
        long sum = 0;
        for (long amount : amounts) {
            sum = Math.addExact(sum, amount);
        }
        long moved = Math.min(sum, most);
        long[] parts = Shares.split(moved, amounts);
        for (int i = 0; i < equal.length; i++) {
            result[equal[i]] = parts[i];
        }
        return moved;
    }

    private static List<Long> list(long[] amounts) {
        return Arrays.stream(amounts).boxed().toList();
    }
}
