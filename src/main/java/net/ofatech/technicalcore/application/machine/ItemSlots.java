package net.ofatech.technicalcore.application.machine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.Slots;

/**
 * The slots of a machine in one item container: first the input slots, then the output slots. Every change is worked out
 * on a copy first, because the game's own check lets two results claim the same empty slot.
 *
 * @param <S> an item stack
 */
public final class ItemSlots<S> implements Slots<S> {

    /** The container. An empty slot is null. */
    public interface Store<S> {

        S get(int slot);

        void set(int slot, S stack);
    }

    /** An ingredient that several items can be, for example any kind of wood. */
    public record Need<S>(Predicate<S> matches, int count) {}

    /** @param named what a screen calls it, or null if it has no name to show */
    public record Wanted<S>(Need<S> need, ItemMatch named) {}

    /** How much of a recipe is there: the ingredients that are complete and the first one that is not. */
    public record Lack(int met, ItemMatch first) {}

    private final ItemStacks<S> items;
    private final Store<S> store;
    private final int inputs;
    private final int outputs;

    public ItemSlots(ItemStacks<S> items, Store<S> store, int inputs, int outputs) {
        this.items = items;
        this.store = store;
        this.inputs = inputs;
        this.outputs = outputs;
    }

    /**
     * Finds the real items for a recipe and leaves them where they are.
     *
     * @param needs the most exact ones first, because each takes the first items that match and moves to others only
     *     when a later one needs them
     * @return the items, or empty if some are missing
     */
    public Optional<List<S>> pick(List<Need<S>> needs) {
        return empty() ? Optional.empty() : pick(copy(0, inputs), needs);
    }

    /** @return empty if nothing of the recipe is there, nothing is missing, or what is missing has no name */
    public Optional<Lack> lacking(List<Wanted<S>> recipe) {
        int met = 0;
        boolean some = false;
        ItemMatch first = null;
        for (Wanted<S> wanted : recipe) {
            if (pick(List.of(wanted.need())).isPresent()) {
                met++;
                some = true;
                continue;
            }
            some |= pick(List.of(new Need<>(wanted.need().matches(), 1))).isPresent();
            first = first == null ? wanted.named() : first;
        }
        return some && first != null ? Optional.of(new Lack(met, first)) : Optional.empty();
    }

    /** @return whether no input slot holds anything, so no recipe needs to be looked at */
    public boolean empty() {
        return IntStream.range(0, inputs).allMatch(slot -> store.get(slot) == null);
    }

    @Override
    public boolean take(List<S> ingredients) {
        List<S> left = copy(0, inputs);
        List<Need<S>> needs = ingredients.stream()
                .map(wanted -> new Need<S>(stack -> items.same(stack, wanted), items.count(wanted)))
                .toList();
        if (pick(left, needs).isEmpty()) {
            return false;
        }
        commit(0, left);
        return true;
    }

    @Override
    public long stored() {
        return copy(inputs, outputs).stream()
                .mapToLong(stack -> stack == null ? 0 : items.count(stack))
                .sum();
    }

    @Override
    public boolean fits(List<S> results) {
        return put(copy(inputs, outputs), results);
    }

    @Override
    public boolean couldFit(List<S> results) {
        return put(new ArrayList<>(Collections.nCopies(outputs, null)), results);
    }

    @Override
    public boolean add(List<S> results) {
        List<S> filled = copy(inputs, outputs);
        if (!put(filled, results)) {
            return false;
        }
        commit(inputs, filled);
        return true;
    }

    /** @return whether these stacks are enough for every need together */
    static <S> boolean covers(ItemStacks<S> items, List<Need<S>> needs, List<S> stacks) {
        return new ItemSlots<S>(items, null, 0, 0)
                .pick(new ArrayList<>(stacks), needs)
                .isPresent();
    }

    /**
     * Each need in turn takes free items. When they are used up, an earlier need moves to another item it can use, so
     * a division is found whenever there is one.
     */
    private Optional<List<S>> pick(List<S> slots, List<Need<S>> needs) {
        int[] free = slots.stream()
                .mapToInt(stack -> stack == null ? 0 : items.count(stack))
                .toArray();
        boolean[][] fits = new boolean[needs.size()][free.length];
        for (int need = 0; need < needs.size(); need++) {
            for (int i = 0; i < free.length; i++) {
                fits[need][i] = free[i] > 0 && needs.get(need).matches().test(slots.get(i));
            }
        }
        int[][] given = new int[needs.size()][free.length];
        for (int need = 0; need < needs.size(); need++) {
            int missing = needs.get(need).count();
            while (missing > 0) {
                int got = give(need, missing, fits, free, given, new boolean[needs.size()]);
                if (got == 0) {
                    return Optional.empty();
                }
                missing -= got;
            }
        }
        List<S> picked = new ArrayList<>();
        for (int[] share : given) {
            for (int i = 0; i < free.length; i++) {
                if (share[i] > 0) {
                    picked.add(items.withCount(slots.get(i), share[i]));
                }
            }
        }
        for (int i = 0; i < free.length; i++) {
            S stack = slots.get(i);
            if (stack != null && free[i] < items.count(stack)) {
                slots.set(i, free[i] == 0 ? null : items.withCount(stack, free[i]));
            }
        }
        return Optional.of(picked);
    }

    /** @return how many more items the need got, at most {@code want} */
    private static int give(int need, int want, boolean[][] fits, int[] free, int[][] given, boolean[] asked) {
        asked[need] = true;
        for (int i = 0; i < free.length; i++) {
            if (fits[need][i] && free[i] > 0) {
                int got = Math.min(want, free[i]);
                free[i] -= got;
                given[need][i] += got;
                return got;
            }
        }
        for (int i = 0; i < free.length; i++) {
            for (int other = 0; fits[need][i] && other < given.length; other++) {
                if (!asked[other] && given[other][i] > 0) {
                    int got = give(other, Math.min(want, given[other][i]), fits, free, given, asked);
                    if (got > 0) {
                        given[other][i] -= got;
                        given[need][i] += got;
                        return got;
                    }
                }
            }
        }
        return 0;
    }

    private boolean put(List<S> slots, List<S> results) {
        for (S result : results) {
            int left = fill(slots, result, items.count(result), false);
            if (fill(slots, result, left, true) > 0) {
                return false;
            }
        }
        return true;
    }

    private int fill(List<S> slots, S result, int count, boolean empty) {
        int left = count;
        for (int i = 0; i < slots.size() && left > 0; i++) {
            S stack = slots.get(i);
            if (empty != (stack == null) || (stack != null && !items.same(stack, result))) {
                continue;
            }
            int before = stack == null ? 0 : items.count(stack);
            int moved = Math.min(left, items.maxCount(result) - before);
            if (moved > 0) {
                slots.set(i, items.withCount(result, before + moved));
                left -= moved;
            }
        }
        return left;
    }

    private List<S> copy(int first, int count) {
        List<S> copy = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            copy.add(store.get(first + i));
        }
        return copy;
    }

    private void commit(int first, List<S> slots) {
        for (int i = 0; i < slots.size(); i++) {
            if (!Objects.equals(store.get(first + i), slots.get(i))) {
                store.set(first + i, slots.get(i));
            }
        }
    }
}
