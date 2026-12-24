package net.ofatech.technicalcore.application.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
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
     * @param needs the most exact ones first, because each takes the first items that match
     * @return the items, or empty if some are missing
     */
    public Optional<List<S>> pick(List<Need<S>> needs) {
        return pick(copy(0, inputs), needs);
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
    public boolean fits(List<S> results) {
        return put(copy(inputs, outputs), results);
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

    /** Takes the items out of {@code slots}. */
    private Optional<List<S>> pick(List<S> slots, List<Need<S>> needs) {
        List<S> picked = new ArrayList<>();
        for (Need<S> need : needs) {
            int missing = need.count();
            for (int i = 0; i < slots.size() && missing > 0; i++) {
                S stack = slots.get(i);
                if (stack == null || !need.matches().test(stack)) {
                    continue;
                }
                int taken = Math.min(missing, items.count(stack));
                int rest = items.count(stack) - taken;
                picked.add(items.withCount(stack, taken));
                slots.set(i, rest == 0 ? null : items.withCount(stack, rest));
                missing -= taken;
            }
            if (missing > 0) {
                return Optional.empty();
            }
        }
        return Optional.of(picked);
    }

    /** Puts the items into {@code slots}, onto matching stacks first. */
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
