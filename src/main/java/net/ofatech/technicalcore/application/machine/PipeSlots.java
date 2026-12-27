package net.ofatech.technicalcore.application.machine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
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
    public long held(int slot) {
        return held(box, firstOutput + slot);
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

    @Override
    public boolean moveAll(Map<Integer, Long> take, Container into) {
        @SuppressWarnings("unchecked") // the game has one kind of item stack, and a pipe never mixes cargo
        PipeSlots<S> to = (PipeSlots<S>) into;
        Set<Refused> refused = new HashSet<>();
        // The same set always fills the same slots.
        Map<Integer, Long> sorted = new TreeMap<>(take);
        while (true) {
            List<Step> steps = plan(sorted, to, refused);
            if (steps == null) {
                return false;
            }
            Step bad = run(steps, to);
            if (bad == null) {
                return true;
            }
            // Each round adds a new pair, so this ends.
            refused.add(new Refused(bad.id, bad.target));
        }
    }

    private record Step(String id, int from, int target, long amount) {}

    private record Refused(String id, int target) {}

    /** @return the step the game refused, after putting everything back, or null when all of it moved */
    private Step run(List<Step> steps, PipeSlots<S> to) {
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            long moved = shift(box, step.from, to.box, step.target, step.amount);
            if (moved < step.amount) {
                putBack(step, moved, to);
                for (int j = i - 1; j >= 0; j--) {
                    putBack(steps.get(j), steps.get(j).amount, to);
                }
                return step;
            }
        }
        return null;
    }

    private void putBack(Step step, long amount, PipeSlots<S> to) {
        if (amount > 0 && shift(to.box, step.target, box, step.from, amount) != amount) {
            throw new IllegalStateException("could not undo a moved set");
        }
    }

    private long shift(Box<S> a, int from, Box<S> b, int target, long amount) {
        long before = held(a, from);
        a.move(from, (int) amount, b, target);
        return before - held(a, from);
    }

    private long held(Box<S> where, int slot) {
        S stack = where.get(slot);
        return stack == null ? 0 : items.count(stack);
    }

    /** Touches no slot. @return null when the whole set does not fit */
    private List<Step> plan(Map<Integer, Long> take, PipeSlots<S> to, Set<Refused> refused) {
        if (take.isEmpty()) {
            return null;
        }
        for (Map.Entry<Integer, Long> entry : take.entrySet()) {
            S stack = box.get(firstOutput + entry.getKey());
            if (stack == null
                    || entry.getValue() <= 0
                    || items.count(stack) < entry.getValue()
                    || !to.accepts.test(stack)) {
                return null;
            }
        }
        return to.oneSlotEach ? intoMachine(take, to, refused) : intoChest(take, to, refused);
    }

    /** Matching stacks first, then empty slots; an item may take several. */
    private List<Step> intoChest(Map<Integer, Long> take, PipeSlots<S> to, Set<Refused> refused) {
        List<S> there = new ArrayList<>();
        long[] count = new long[to.inputs];
        for (int t = 0; t < to.inputs; t++) {
            there.add(to.box.get(t));
            count[t] = held(to.box, t);
        }
        List<Step> steps = new ArrayList<>();
        for (Map.Entry<Integer, Long> entry : take.entrySet()) {
            int from = firstOutput + entry.getKey();
            S stack = box.get(from);
            String id = items.id(stack);
            long left = entry.getValue();
            for (boolean empty : new boolean[] {false, true}) {
                for (int t = 0; t < to.inputs && left > 0; t++) {
                    S lying = there.get(t);
                    if (empty != (lying == null)
                            || (lying != null && !items.same(stack, lying))
                            || refused.contains(new Refused(id, t))) {
                        continue;
                    }
                    long n = Math.min(left, items.maxCount(stack) - count[t]);
                    if (n > 0) {
                        there.set(t, stack);
                        count[t] += n;
                        steps.add(new Step(id, from, t, n));
                        left -= n;
                    }
                }
            }
            if (left > 0) {
                return null;
            }
        }
        return steps;
    }

    /** One input slot for each item, trying every choice so that a set that fits is not refused. */
    private List<Step> intoMachine(Map<Integer, Long> take, PipeSlots<S> to, Set<Refused> refused) {
        Map<String, List<Integer>> groups = new LinkedHashMap<>();
        for (int slot : take.keySet()) {
            S stack = box.get(firstOutput + slot);
            List<Integer> group = groups.computeIfAbsent(items.id(stack), id -> new ArrayList<>());
            if (!group.isEmpty() && !items.same(stack, box.get(firstOutput + group.get(0)))) {
                return null;
            }
            group.add(slot);
        }
        List<String> ids = new ArrayList<>(groups.keySet());
        List<Integer> chosen = new ArrayList<>();
        if (!place(take, groups, ids, chosen, to, refused)) {
            return null;
        }
        List<Step> steps = new ArrayList<>();
        for (int g = 0; g < ids.size(); g++) {
            for (int slot : groups.get(ids.get(g))) {
                steps.add(new Step(ids.get(g), firstOutput + slot, chosen.get(g), take.get(slot)));
            }
        }
        return steps;
    }

    private boolean place(
            Map<Integer, Long> take,
            Map<String, List<Integer>> groups,
            List<String> ids,
            List<Integer> chosen,
            PipeSlots<S> to,
            Set<Refused> refused) {
        if (chosen.size() == ids.size()) {
            return true;
        }
        String id = ids.get(chosen.size());
        S sample = box.get(firstOutput + groups.get(id).get(0));
        long total = groups.get(id).stream().mapToLong(take::get).sum();
        for (int t = 0; t < to.inputs; t++) {
            S lying = to.box.get(t);
            if (chosen.contains(t)
                    || refused.contains(new Refused(id, t))
                    || (lying != null && !items.same(sample, lying))
                    || items.maxCount(sample) - held(to.box, t) < total) {
                continue;
            }
            if (lying == null) {
                List<S> present = new ArrayList<>(to.inputStacks());
                for (int g = 0; g < chosen.size(); g++) {
                    present.add(box.get(firstOutput + groups.get(ids.get(g)).get(0)));
                }
                if (to.hasInput(id, t) || !to.starts.test(sample, present)) {
                    continue;
                }
            }
            chosen.add(t);
            if (place(take, groups, ids, chosen, to, refused)) {
                return true;
            }
            chosen.remove(chosen.size() - 1);
        }
        return false;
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
