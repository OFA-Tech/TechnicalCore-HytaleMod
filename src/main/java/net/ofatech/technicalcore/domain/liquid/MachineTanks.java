package net.ofatech.technicalcore.domain.liquid;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;

/**
 * The tanks of one machine.
 *
 * @param inputs what recipes take from, filled by pipes
 * @param outputs what recipes fill, emptied by pipes
 */
public record MachineTanks(List<Tank> inputs, List<Tank> outputs) {

    /** What a job gives into a tank of a kind, with the energy value it was checked with. */
    public record Output(String kind, TankData data) {}

    /** @return the energy of what was taken, or empty if the inputs do not hold all of it, then nothing is taken */
    public OptionalLong take(List<ContentAmount> needs) {
        Map<String, Long> wanted = new HashMap<>();
        needs.forEach(need -> wanted.merge(need.content(), need.amount(), Long::sum));
        for (var need : wanted.entrySet()) {
            long held = inputs.stream()
                    .filter(tank -> need.getKey().equals(tank.data().content()))
                    .mapToLong(tank -> tank.data().amount())
                    .sum();
            if (held < need.getValue()) {
                return OptionalLong.empty();
            }
        }
        long energy = 0;
        for (Tank tank : inputs) {
            String content = tank.data().content();
            long taken = Math.min(tank.data().amount(), wanted.getOrDefault(content, 0L));
            if (taken > 0) {
                energy += taken * tank.data().worth();
                tank.drain(taken);
                wanted.merge(content, -taken, Long::sum);
            }
        }
        return OptionalLong.of(energy);
    }

    /** @return whether all of it has room at once */
    /** @return what {@link #take} would give, without taking anything */
    public OptionalLong energyOf(List<ContentAmount> needs) {
        return new MachineTanks(inputs.stream().map(Tank::copy).toList(), outputs).take(needs);
    }

    public boolean fits(List<Output> results) {
        return fill(copies(), results);
    }

    /** @return false, adding nothing, if not all of it fits */
    public boolean add(List<Output> results) {
        return fits(results) && fill(outputs, results);
    }

    /** @return whether a pipe may fill this input tank with a content: two input tanks never start with the same */
    public boolean takes(int input, String content) {
        Tank tank = inputs.get(input);
        return tank.accepts(content)
                && (content.equals(tank.data().content())
                        || inputs.stream()
                                .noneMatch(other -> content.equals(other.data().content())));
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
