package net.ofatech.technicalcore.domain.liquid;

import java.util.Arrays;
import java.util.HashMap;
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

    /** What a job gives into a tank of a kind, with the energy value it was checked with. */
    public record Output(String kind, TankData data) {
        public Output {
            Guard.notBlank(kind, "kind");
            // Nothing, or no kind, would never fit a tank, and the job would wait for ever.
            if (data.content() == null) {
                throw new DomainException("A recipe cannot pour out nothing");
            }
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

    /** @return whether all of it has room at once */
    public boolean fits(List<Output> results) {
        return fill(copies(), results);
    }

    /** @return false, adding nothing, if not all of it fits */
    public boolean add(List<Output> results) {
        return fits(results)
                && fill(
                        outputs,
                        results.stream()
                                .map(result -> new Output(result.kind(), capped(result.data())))
                                .toList());
    }

    /** @return whether a pipe may fill this input tank with a content: two input tanks never start with the same */
    public boolean takes(int input, String content) {
        Tank tank = inputs.get(input);
        return tank.accepts(content)
                && (content.equals(tank.data().content())
                        || inputs.stream()
                                .noneMatch(other -> content.equals(other.data().content())));
    }

    /** The value a job saved may be from an earlier run. */
    private TankData capped(TankData data) {
        return new TankData(data.content(), data.amount(), Math.min(data.worth(), value.applyAsLong(data.content())));
    }

    private List<Tank> copies() {
        return outputs.stream().map(Tank::copy).toList();
    }

    // shortcut: greedy, so two contents sharing empty tanks of different sizes can be refused though another
    // order would fit; try other orders when a machine of ours has such tanks
    private static boolean fill(List<Tank> tanks, List<Output> results) {
        for (Output result : results) {
            String content = result.data().content();
            long left = result.data().amount();
            for (boolean empty : new boolean[] {false, true}) {
                for (Tank tank : tanks) {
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
