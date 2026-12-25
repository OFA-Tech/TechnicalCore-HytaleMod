package net.ofatech.technicalcore.domain.liquid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.function.ToLongFunction;
import java.util.stream.Stream;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * The tanks of one machine.
 *
 * @param inputs what recipes take from, filled by pipes
 * @param outputs what recipes fill, emptied by pipes
 */
public record MachineTanks(List<Tank> inputs, List<Tank> outputs, ToLongFunction<String> value) {

    /**
     * What one tank holds, as a machine saves it.
     *
     * @param index among the tanks of its side
     */
    public record Stored(boolean input, int index, String kind, TankData data) {
        public Stored {
            Guard.notBlank(kind, "kind");
            if (index < 0 || data.content() == null) {
                throw new DomainException("Only a tank that holds something is saved, not " + index);
            }
        }
    }

    /**
     * What a job gives into a tank of a kind. Its energy value is the one the recipe was checked with; pouring gives no
     * more than a unit is worth in that server run.
     */
    public record Output(String kind, TankData data) {
        public Output {
            Guard.notBlank(kind, "kind");
            // Nothing, or no kind, would never fit a tank, and the job would wait for ever.
            if (data.content() == null) {
                throw new DomainException("A recipe cannot pour out nothing");
            }
            Guard.inRange(data.amount(), 1, ContentAmount.MOST, "amount");
        }
    }

    /**
     * A unit counts no more than it is worth in this server run, whatever was stored.
     *
     * @return the energy of what was taken, or empty if the inputs do not hold all of it or its energy is too large to
     *     count, then nothing is taken
     */
    public OptionalLong take(List<ContentAmount> needs) {
        long[] plan = plan(needs);
        OptionalLong energy = energy(plan);
        if (energy.isPresent()) {
            for (int i = 0; i < plan.length; i++) {
                if (plan[i] > 0) {
                    inputs.get(i).drain(plan[i]);
                }
            }
        }
        return energy;
    }

    /** @return what {@link #take} would give, without taking anything */
    public OptionalLong energyOf(List<ContentAmount> needs) {
        return energy(plan(needs));
    }

    /** @return how much each input tank gives, or null if together they do not hold all of it */
    private long[] plan(List<ContentAmount> needs) {
        Map<List<String>, Long> wanted = new HashMap<>();
        needs.forEach(need -> wanted.merge(List.of(need.kind(), need.content()), need.amount(), Long::sum));
        long[] plan = new long[inputs.size()];
        for (var need : wanted.entrySet()) {
            long left = need.getValue();
            for (int i = 0; i < plan.length; i++) {
                Tank tank = inputs.get(i);
                if (need.getKey().equals(Arrays.asList(tank.cargo(), tank.data().content()))) {
                    plan[i] = Math.min(left, tank.data().amount());
                    left -= plan[i];
                }
            }
            if (left > 0) {
                return null;
            }
        }
        return plan;
    }

    private OptionalLong energy(long[] plan) {
        if (plan == null) {
            return OptionalLong.empty();
        }
        long energy = 0;
        try {
            for (int i = 0; i < plan.length; i++) {
                if (plan[i] > 0) {
                    TankData data = inputs.get(i).data();
                    long worth = Math.min(data.worth(), value.applyAsLong(data.content()));
                    energy = Math.addExact(energy, Math.multiplyExact(plan[i], worth));
                }
            }
        } catch (ArithmeticException e) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(energy);
    }

    /** @return puts every tank back to what it holds now */
    public Runnable snapshot() {
        List<Tank> all = Stream.concat(inputs.stream(), outputs.stream()).toList();
        List<TankData> before = all.stream().map(Tank::data).toList();
        return () -> {
            for (int i = 0; i < all.size(); i++) {
                all.get(i).restore(before.get(i));
            }
        };
    }

    public boolean none() {
        return inputs.isEmpty() && outputs.isEmpty();
    }

    /** @return what the tanks hold now */
    public List<Stored> stored() {
        List<Stored> all = new ArrayList<>();
        for (boolean input : new boolean[] {true, false}) {
            List<Tank> side = input ? inputs : outputs;
            for (int i = 0; i < side.size(); i++) {
                if (side.get(i).data().content() != null) {
                    all.add(new Stored(
                            input, i, side.get(i).cargo(), side.get(i).data()));
                }
            }
        }
        return all;
    }

    /** @return whether all of it would have room in empty output tanks, so that waiting can help */
    public boolean couldHold(List<Output> results) {
        return fill(outputs.stream().map(Tank::emptied).toList(), results);
    }

    /** @return whether all of it has room at once */
    public boolean fits(List<Output> results) {
        return fill(copies(), results);
    }

    /** @return false, adding nothing, if not all of it fits */
    public boolean add(List<Output> results) {
        List<Output> poured = results.stream()
                .map(result -> new Output(result.kind(), capped(result.data())))
                .toList();
        if (fits(results)) {
            return fill(outputs, poured);
        }
        // What no empty tank would hold, as after an upgrade is taken out, would wait for ever.
        return !couldHold(results) && pourOver(copies(), poured) && pourOver(outputs, poured);
    }

    /** @return whether there is a tank of its kind for each content, whatever is in them */
    public boolean hasTankForEach(List<Output> results) {
        return pourOver(outputs.stream().map(Tank::emptied).toList(), results);
    }

    /** Each content into an empty tank of its own, whatever its size. */
    private static boolean pourOver(List<Tank> tanks, List<Output> results) {
        Map<List<String>, TankData> contents = new LinkedHashMap<>();
        for (Output result : results) {
            contents.merge(
                    List.of(result.kind(), result.data().content()),
                    result.data(),
                    (one, other) -> new TankData(
                            one.content(), one.amount() + other.amount(), Math.min(one.worth(), other.worth())));
        }
        for (var content : contents.entrySet()) {
            Tank free = tanks.stream()
                    .filter(tank -> tank.cargo().equals(content.getKey().getFirst())
                            && tank.data().content() == null
                            && tank.accepts(content.getValue().content()))
                    .findFirst()
                    .orElse(null);
            if (free == null) {
                return false;
            }
            free.restore(content.getValue());
        }
        return true;
    }

    /** The value a job saved may be from an earlier run. */
    private TankData capped(TankData data) {
        return new TankData(data.content(), data.amount(), Math.min(data.worth(), value.applyAsLong(data.content())));
    }

    private List<Tank> copies() {
        return outputs.stream().map(Tank::copy).toList();
    }

    // shortcut: largest first into the roomiest tank. A content that partly has a tank already can still be    //
    // refused though another order would fit.
    private static boolean fill(List<Tank> tanks, List<Output> results) {
        for (Output result : results.stream()
                .sorted(Comparator.comparingLong((Output each) -> each.data().amount())
                        .reversed())
                .toList()) {
            String content = result.data().content();
            long left = result.data().amount();
            for (boolean empty : new boolean[] {false, true}) {
                for (Tank tank : tanks.stream()
                        .sorted(Comparator.comparingLong(Tank::room).reversed())
                        .toList()) {
                    if (left > 0
                            && tank.cargo().equals(result.kind())
                            && empty == (tank.data().content() == null)
                            && tank.accepts(content)
                            && tank.room() > 0) {
                        long moved = Math.min(left, tank.room());
                        tank.fill(content, moved, result.data().worth());
                        left -= moved;
                    }
                }
            }
            if (left > 0) {
                return false;
            }
        }
        return true;
    }
}
