package net.ofatech.technicalcore.application.machine;

import java.util.List;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.ofatech.technicalcore.domain.pipe.Container;
import net.ofatech.technicalcore.domain.pipe.ContentKind;

/**
 * The slots of a block as a pipe sees them.
 *
 * @param <S> an item stack
 */
public final class PipeSlots<S> implements Container {

    /** The game's item container. An empty slot is null. */
    public interface Box<S> {

        /** @return equal for every view of the same container */
        Object identity();

        S get(int slot);

        /**
         * Moves in one step, or changes nothing if a slot refuses. Asked only for a target that is empty or holds the
         * same item, with room for {@code count}.
         */
        void move(int slot, int count, Box<S> into, int target);
    }

    private final ItemStacks<S> items;
    private final Box<S> box;
    private final int inputs;
    /** How many of the input slots, from the first, are for fuel. An item may hold one of those and one other. */
    private final int fuel;

    private final int firstOutput;
    private final int size;
    private final Predicate<S> accepts;
    /** Whether an item may be in only one input slot. */
    private final boolean oneSlotEach;
    /** Whether one more input slot may take this item, given what lies in them. */
    private final BiPredicate<S, List<S>> starts;

    private PipeSlots(
            ItemStacks<S> items,
            Box<S> box,
            int fuel,
            int inputs,
            int firstOutput,
            int size,
            Predicate<S> accepts,
            boolean oneSlotEach,
            BiPredicate<S, List<S>> starts) {
        this.items = items;
        this.box = box;
        this.fuel = fuel;
        this.inputs = inputs;
        this.firstOutput = firstOutput;
        this.size = size;
        this.accepts = accepts;
        this.oneSlotEach = oneSlotEach;
        this.starts = starts;
    }

    /** Takes and gives in every slot. */
    public static <S> PipeSlots<S> chest(ItemStacks<S> items, Box<S> box, int size) {
        return new PipeSlots<>(items, box, 0, size, 0, size, stack -> true, false, (stack, present) -> true);
    }

    /**
     * Takes into the input slots, which come first, and gives from the others. An item never starts a second input slot,
     * so a chest full of one ingredient leaves room for the next.
     *
     * @param accepts what may go into the input slots
     */
    public static <S> PipeSlots<S> machine(
            ItemStacks<S> items,
            Box<S> box,
            int inputs,
            int size,
            Predicate<S> accepts,
            BiPredicate<S, List<S>> starts) {
        return new PipeSlots<>(items, box, 0, inputs, inputs, size, accepts, true, starts);
    }

    /**
     * A furnace of the game: fuel slots, then input slots, then results. The furnace's own slot filters say what
     * each takes.
     */
    public static <S> PipeSlots<S> furnace(ItemStacks<S> items, Box<S> box, int fuel, int inputs, int size) {
        return new PipeSlots<>(
                items, box, fuel, fuel + inputs, fuel + inputs, size, stack -> true, true, (stack, present) -> true);
    }

    public static <S> PipeSlots<S> machine(
            ItemStacks<S> items, Box<S> box, int inputs, int size, Predicate<S> accepts) {
        return machine(items, box, inputs, size, accepts, (stack, present) -> true);
    }

    @Override
    public Object identity() {
        return box.identity();
    }

    @Override
    public String cargo() {
        return ContentKind.ITEMS;
    }

    @Override
    public int slots() {
        return size - firstOutput;
    }

    @Override
    public String offered(int slot) {
        S stack = box.get(firstOutput + slot);
        return stack == null ? null : items.filterId(stack);
    }

    @Override
    public boolean offeredMatches(int slot, String entry) {
        S stack = box.get(firstOutput + slot);
        return stack != null && items.matches(stack, entry);
    }

    @Override
    public long count(String entry, boolean into, long upTo) {
        long sum = 0;
        for (int slot = into ? 0 : firstOutput; slot < (into ? inputs : size) && sum < upTo; slot++) {
            S stack = box.get(slot);
            sum += stack != null && items.matches(stack, entry) ? items.count(stack) : 0;
        }
        return Math.min(sum, upTo);
    }

    @Override
    public long move(int slot, long most, Container into) {
        @SuppressWarnings("unchecked") // the game has one kind of item stack, and a pipe never mixes cargo
        PipeSlots<S> to = (PipeSlots<S>) into;
        int from = firstOutput + slot;
        S stack = box.get(from);
        if (stack == null || !to.accepts.test(stack)) {
            return 0;
        }
        long left = most - fill(from, most, to, false);
        return most - left + fill(from, left, to, true);
    }

    /** @return whether the item already lies in another slot of the same group as the target */
    private boolean hasInput(String id, int target) {
        return IntStream.range(target < fuel ? 0 : fuel, target < fuel ? fuel : inputs)
                .mapToObj(box::get)
                .anyMatch(stack -> stack != null && items.id(stack).equals(id));
    }

    /** Counts by looking at the slot again, because the game may refuse a move. */
    private List<S> inputStacks() {
        return IntStream.range(0, inputs)
                .mapToObj(box::get)
                .filter(Objects::nonNull)
                .toList();
    }

    private long fill(int from, long most, PipeSlots<S> to, boolean empty) {
        long left = most;
        for (int target = 0; target < to.inputs && left > 0; target++) {
            S stack = box.get(from);
            if (stack == null) {
                break;
            }
            S there = to.box.get(target);
            if (empty != (there == null)
                    || (there != null && !items.same(stack, there))
                    || (empty && to.oneSlotEach && to.hasInput(items.id(stack), target))) {
                continue;
            }
            // Asked for each new slot, because what lies there changes during a pass.
            if (empty && !to.starts.test(stack, to.inputStacks())) {
                break;
            }
            int room = items.maxCount(stack) - (there == null ? 0 : items.count(there));
            int count = (int) Math.min(left, Math.min(room, items.count(stack)));
            if (count > 0) {
                box.move(from, count, to.box, target);
                S rest = box.get(from);
                left -= items.count(stack) - (rest == null ? 0 : items.count(rest));
            }
        }
        return most - left;
    }
}
