package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.machine.ItemSlotsTest.Items;
import net.ofatech.technicalcore.application.machine.ItemSlotsTest.Stack;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeGrid;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class PipeSlotsTest {

    private final Items items = new Items();

    @Test
    void twoItemsThatServeTheSameIngredientNeverFillBothSlots() {
        Box box = new Box(null, null, null);
        PipeSlots<Stack> machine = machine(box, recipe("alloy", bar(), only("coal")));
        Box chest = new Box(stack("iron_a", 5), stack("iron_b", 5), stack("coal", 5));

        for (int slot = 0; slot < 3; slot++) {
            chest(chest).move(slot, 5, machine);
        }

        assertThat(box.slots).containsExactly(stack("iron_a", 5), stack("coal", 5), null);
    }

    @Test
    void theFirstItemsOfTwoRecipesNeverFillBothSlots() {
        Box box = new Box(null, null, null);
        PipeSlots<Stack> machine =
                machine(box, recipe("glass", only("rock"), only("sand")), recipe("steel", only("iron"), only("coal")));
        Box chest = new Box(stack("rock", 5), stack("iron", 5), stack("sand", 5));

        for (int slot = 0; slot < 3; slot++) {
            chest(chest).move(slot, 5, machine);
        }

        assertThat(box.slots).containsExactly(stack("rock", 5), stack("sand", 5), null);
    }

    @Test
    void aSlotWithSomethingUselessLeavesRoomOnlyForARecipeThatStillFits() {
        Box box = new Box(stack("dirt", 1), null, null);
        PipeSlots<Stack> machine =
                machine(box, recipe("alloy", only("iron"), only("coal")), recipe("sand", only("rock")));
        Box chest = new Box(stack("iron", 5), stack("rock", 5));

        assertThat(chest(chest).move(0, 5, machine)).isZero();
        assertThat(chest(chest).move(1, 5, machine)).isEqualTo(5);
    }

    @Test
    void aStackThatAlreadyLiesThereIsFilledUpAlsoWhenNoNewSlotMayStart() {
        Box box = new Box(stack("iron", 1), stack("dirt", 1), null);
        PipeSlots<Stack> machine = machine(box, recipe("alloy", only("iron"), only("coal")));

        assertThat(chest(new Box(stack("iron", 4))).move(0, 4, machine)).isEqualTo(4);
    }

    @Test
    void anEarlierStackMovesToAnotherIngredientSoTheMissingOneStillGetsItsSlot() {
        Box box = new Box(stack("gold", 1), null, null);
        PipeSlots<Stack> machine = machine(box, recipe("plate", metal(), only("gold")));

        assertThat(chest(new Box(stack("iron", 5))).move(0, 5, machine)).isEqualTo(5);
    }

    @Test
    void aSlotStartsExactlyWhenTryingEveryAssignmentSaysSo() {
        AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());
        Random random = new Random(1);
        List<String> ids = List.of("a", "b", "c", "d", "e");
        for (int round = 0; round < 3_000; round++) {
            int inputs = 1 + random.nextInt(4);
            List<PipeRecipes.Need<Stack>> needs = new ArrayList<>();
            List<Set<String>> wanted = new ArrayList<>();
            for (int need = random.nextInt(4); need >= 0; need--) {
                Set<String> takes = new HashSet<>(List.of(ids.get(random.nextInt(5))));
                ids.stream().filter(id -> random.nextInt(4) == 0).forEach(takes::add);
                wanted.add(takes);
                needs.add(new PipeRecipes.Need<>("need" + need, stack -> takes.contains(stack.id()), null, 1));
            }
            List<String> shuffled = new ArrayList<>(ids);
            Collections.shuffle(shuffled, random);
            List<Stack> present = shuffled.subList(0, random.nextInt(inputs)).stream()
                    .map(id -> stack(id, 1))
                    .toList();
            Stack offered = stack(shuffled.getLast(), 1);
            List<Stack> with = new ArrayList<>(present);
            with.add(offered);
            int after = most(wanted, with, 0, 0);
            boolean expected = needs.size() <= inputs
                    && after > most(wanted, present, 0, 0)
                    && needs.size() - after <= inputs - present.size() - 1;

            boolean starts = PipeRecipes.starts(
                    lists,
                    List.of(new PipeRecipes.Candidate<>("recipes", "test:r" + round, () -> needs)),
                    offered,
                    present,
                    inputs,
                    items);

            assertThat(starts)
                    .as("%s %s + %s in %s", wanted, present, offered, inputs)
                    .isEqualTo(expected);
        }
    }

    /** The most needs that can each have a stack of their own, by trying every way. */
    private static int most(List<Set<String>> needs, List<Stack> stacks, int need, int used) {
        if (need == needs.size()) {
            return 0;
        }
        int best = most(needs, stacks, need + 1, used);
        for (int i = 0; i < stacks.size(); i++) {
            if ((used & 1 << i) == 0 && needs.get(need).contains(stacks.get(i).id())) {
                best = Math.max(best, 1 + most(needs, stacks, need + 1, used | 1 << i));
            }
        }
        return best;
    }

    private static PipeRecipes.Need<Stack> metal() {
        return new PipeRecipes.Need<>(
                "metal", stack -> stack.id().equals("gold") || stack.id().equals("iron"), null, 1);
    }

    private PipeSlots<Stack> machine(Box box, PipeRecipes.Candidate<Stack>... recipes) {
        AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());
        return PipeSlots.machine(
                items,
                box,
                2,
                3,
                stack -> true,
                (stack, present) -> PipeRecipes.starts(lists, List.of(recipes), stack, present, 2, items));
    }

    @SafeVarargs
    private static PipeRecipes.Candidate<Stack> recipe(String id, PipeRecipes.Need<Stack>... needs) {
        return new PipeRecipes.Candidate<>("recipes", id, () -> List.of(needs));
    }

    private static PipeRecipes.Need<Stack> only(String id) {
        return new PipeRecipes.Need<>(id, stack -> stack.id().equals(id), stack(id, 1), 1);
    }

    private static PipeRecipes.Need<Stack> bar() {
        return new PipeRecipes.Need<>("bar", stack -> stack.id().startsWith("iron"), null, 1);
    }

    @Test
    void fillsMatchingStacksBeforeEmptySlots() {
        Box from = new Box(stack("ore", 5));
        Box to = new Box(null, stack("coal", 1), stack("ore", 8));

        assertThat(chest(from).move(0, 5, chest(to))).isEqualTo(5);

        assertThat(from.slots).containsExactly((Stack) null);
        assertThat(to.slots).containsExactly(stack("ore", 3), stack("coal", 1), stack("ore", 10));
    }

    @Test
    void movesNoMoreThanAskedAndKeepsWhatDoesNotFit() {
        Box from = new Box(stack("ore", 5));
        Box to = new Box(stack("ore", 9), stack("coal", 1));

        assertThat(chest(from).move(0, 3, chest(to))).isEqualTo(1);
        assertThat(from.slots).containsExactly(stack("ore", 4));

        assertThat(chest(from).move(0, 3, chest(to))).isZero();
        assertThat(from.slots).containsExactly(stack("ore", 4));
        assertThat(to.slots).containsExactly(stack("ore", 10), stack("coal", 1));

        Box empty = new Box((Stack) null);
        assertThat(chest(from).move(0, 3, chest(empty))).isEqualTo(3);
        assertThat(empty.slots).containsExactly(stack("ore", 3));
    }

    @Test
    void aMachineGivesOnlyItsResultsAndTakesOnlyIntoItsInputs() {
        Box box = new Box(stack("ore", 1), null, null, stack("bar", 2));
        PipeSlots<Stack> machine =
                PipeSlots.machine(items, box, 2, 4, stack -> items.id(stack).equals("ore"));

        assertThat(machine.slots()).isEqualTo(2);
        assertThat(machine.offered(0)).isNull();
        assertThat(machine.offered(1)).isEqualTo("bar");

        Box chest = new Box(stack("coal", 4), stack("ore", 4), null);
        assertThat(chest(chest).move(0, 4, machine)).isZero();
        assertThat(chest(chest).move(1, 4, machine)).isEqualTo(4);
        assertThat(machine.move(1, 8, chest(chest))).isEqualTo(2);

        assertThat(box.slots).containsExactly(stack("ore", 5), null, null, null);
        assertThat(chest.slots).containsExactly(stack("coal", 4), stack("bar", 2), null);
    }

    @Test
    void oneIngredientNeverTakesTheRoomOfTheOther() {
        Box box = new Box(null, null, null);
        PipeSlots<Stack> machine = PipeSlots.machine(items, box, 2, 3, stack -> true);
        Box chest = new Box(stack("ore", 10), stack("ore", 10), stack("coal", 10));

        assertThat(chest(chest).move(0, 10, machine)).isEqualTo(10);
        assertThat(chest(chest).move(1, 10, machine)).isZero();
        assertThat(chest(chest).move(2, 10, machine)).isEqualTo(10);

        assertThat(box.slots).containsExactly(stack("ore", 10), stack("coal", 10), null);
        assertThat(chest.slots).containsExactly(null, stack("ore", 10), null);
    }

    @Test
    void whatDoesNotFitTheFirstInputSlotStaysInTheChest() {
        Box box = new Box(stack("ore", 8), null, null);
        Box chest = new Box(stack("ore", 5));

        assertThat(chest(chest).move(0, 5, PipeSlots.machine(items, box, 2, 3, stack -> true)))
                .isEqualTo(2);

        assertThat(box.slots).containsExactly(stack("ore", 10), null, null);
        assertThat(chest.slots).containsExactly(stack("ore", 3));
    }

    @Test
    void aSlotThatRefusesIsSkipped() {
        Box from = new Box(stack("ore", 5));
        Box to = new Box(null, null);
        to.locked.add(0);

        assertThat(chest(from).move(0, 5, chest(to))).isEqualTo(5);
        assertThat(to.slots).containsExactly(null, stack("ore", 5));

        to.locked.add(1);
        assertThat(chest(to).move(1, 5, chest(from))).isZero();
        assertThat(to.slots).containsExactly(null, stack("ore", 5));
    }

    @Test
    void aFilterThatNamesALiquidAlsoMeansItsFullBucket() {
        Filter water = Filter.of(List.of("controlcore:water"), false);
        assertThat(piped(water)).containsExactly(stack("bucket_water", 1), null, null);

        Filter allButWater = Filter.of(List.of("controlcore:water"), true);
        assertThat(piped(allButWater)).containsExactly(stack("bucket", 1), stack("ore", 1), null);
    }

    /** What a chest with a full bucket, an empty one and ore sends through a pipe with this filter. */
    private Stack[] piped(Filter filter) {
        Box from = new Box(stack("bucket_water", 1), stack("bucket", 1), stack("ore", 1));
        Box to = new Box(null, null, null);
        PipeGrid grid = new PipeGrid();
        grid.add(
                new BlockPos(0, 0, 0),
                PipeType.carrying(ContentKind.ITEMS, 8).and(ContentKind.LIQUIDS, 1_000),
                Access.NOBODY,
                Map.of(
                        Face.WEST,
                        PipeFace.of(FaceMode.PULL, filter),
                        Face.EAST,
                        PipeFace.of(FaceMode.PUSH, Filter.NONE)));
        for (int i = 0; i < 200; i++) {
            grid.step(50, (pipe, face) -> chest(face == Face.WEST ? from : to));
        }
        return to.slots;
    }

    @Test
    void anEmptySlotGivesNothing() {
        assertThat(chest(new Box((Stack) null)).move(0, 5, chest(new Box((Stack) null))))
                .isZero();
    }

    @Test
    void twoViewsOfTheSameBoxAreTheSameContainer() {
        Box box = new Box(stack("ore", 5));

        assertThat(chest(box).identity()).isEqualTo(chest(box).identity());
        assertThat(chest(box).identity())
                .isNotEqualTo(chest(new Box(stack("ore", 5))).identity());
    }

    private PipeSlots<Stack> chest(Box box) {
        return PipeSlots.chest(items, box, box.slots.length);
    }

    private static Stack stack(String id, int count) {
        return new Stack(id, count);
    }

    /** Behaves like Hytale's slot to slot move: it swaps when the target holds something else. */
    private final class Box implements PipeSlots.Box<Stack> {
        private final Stack[] slots;
        private final Set<Integer> locked = new HashSet<>();

        private Box(Stack... slots) {
            this.slots = slots;
        }

        @Override
        public Object identity() {
            return this;
        }

        @Override
        public Stack get(int slot) {
            return slots[slot];
        }

        @Override
        public void move(int slot, int count, PipeSlots.Box<Stack> into, int target) {
            Box to = (Box) into;
            if (locked.contains(slot) || to.locked.contains(target)) {
                return;
            }
            Stack stack = slots[slot];
            Stack there = to.slots[target];
            if (there != null && !items.same(stack, there)) {
                slots[slot] = there;
                to.slots[target] = stack;
                return;
            }
            int before = there == null ? 0 : items.count(there);
            int moved = Math.min(count, items.maxCount(stack) - before);
            int rest = items.count(stack) - moved;
            to.slots[target] = items.withCount(stack, before + moved);
            slots[slot] = rest == 0 ? null : items.withCount(stack, rest);
        }

        @Override
        public String toString() {
            return Arrays.toString(slots);
        }
    }
}
