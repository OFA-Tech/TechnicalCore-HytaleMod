package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import net.ofatech.technicalcore.application.machine.ItemSlots.Need;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import org.junit.jupiter.api.Test;

class ItemSlotsTest {

    record Stack(String id, int count) {}

    /** Two input slots, then two output slots. */
    private final Stack[] stored = new Stack[4];

    private final ItemSlots<Stack> slots = new ItemSlots<>(new Items(), new Stored(), 2, 2);

    @Test
    void takesIngredientsFromSeveralInputSlots() {
        put(ore(3), ore(4), null, null);

        assertThat(slots.take(List.of(ore(5)))).isTrue();

        assertThat(stored).containsExactly(null, ore(2), null, null);
    }

    @Test
    void countsTheItemsInTheOutputSlotsOnly() {
        put(ore(9), null, bar(2), coal(3));

        assertThat(slots.stored()).isEqualTo(5);
    }

    @Test
    void namesTheFirstIngredientThatIsMissing() {
        put(ore(3), null, null, null);

        assertThat(slots.lacking(List.of(wanted("ore", 3), wanted("coal", 1), wanted("bar", 1))))
                .contains(new ItemSlots.Lack(1, ItemMatch.item("coal")));
        assertThat(slots.lacking(List.of(wanted("ore", 4))))
                .as("too few of it")
                .contains(new ItemSlots.Lack(0, ItemMatch.item("ore")));
    }

    @Test
    void namesNothingWithoutAnyOfTheRecipeOrWithAllOfIt() {
        put(ore(3), null, null, null);

        assertThat(slots.lacking(List.of(wanted("coal", 1)))).isEmpty();
        assertThat(slots.lacking(List.of(wanted("ore", 3)))).isEmpty();
        assertThat(slots.lacking(List.of(wanted("ore", 3), new ItemSlots.Wanted<>(need(1, "coal"), null))))
                .as("the missing one has no name")
                .isEmpty();
    }

    private static ItemSlots.Wanted<Stack> wanted(String id, int count) {
        return new ItemSlots.Wanted<>(need(count, id), ItemMatch.item(id));
    }

    @Test
    void takesNothingIfOneIngredientIsMissing() {
        put(ore(3), null, null, null);

        assertThat(slots.take(List.of(ore(1), coal(1)))).isFalse();

        assertThat(stored).containsExactly(ore(3), null, null, null);
    }

    @Test
    void anotherDivisionIsUsedWhenTheFirstOneLeavesAnIngredientShort() {
        put(ore(1), coal(1), null, null);

        var picked = slots.pick(List.of(need(1, "ore", "coal"), need(1, "ore")));

        assertThat(picked).contains(List.of(coal(1), ore(1)));
    }

    @Test
    void anIngredientGivesUpOnlyAsMuchAsTheOtherOneNeeds() {
        put(ore(3), coal(2), null, null);

        var picked = slots.pick(List.of(need(3, "ore", "coal"), need(2, "ore")));

        assertThat(picked).contains(List.of(ore(1), coal(2), ore(2)));
        assertThat(slots.pick(List.of(need(4, "ore", "coal"), need(2, "ore")))).isEmpty();
    }

    @Test
    void aDivisionThatNeedsTwoIngredientsToMoveIsFound() {
        ItemSlots<Stack> three = new ItemSlots<>(new Items(), new Stored(), 3, 1);
        put(ore(1), coal(1), bar(1), null);

        var picked = three.pick(List.of(need(1, "ore", "coal"), need(1, "coal", "bar"), need(1, "ore")));

        assertThat(picked).contains(List.of(coal(1), bar(1), ore(1)));
    }

    @Test
    void anIngredientMovesNoMoreThanItHad() {
        put(ore(1), coal(5), null, null);

        assertThat(slots.pick(List.of(need(1, "ore", "coal"), need(3, "ore")))).isEmpty();
    }

    @Test
    void theIngredientListedFirstGetsAnItemBothCanUse() {
        put(coal(1), ore(1), null, null);

        assertThat(slots.pick(List.of(need(1, "ore", "coal"), need(1, "ore", "coal"))))
                .contains(List.of(coal(1), ore(1)));
    }

    private static Need<Stack> need(int count, String... ids) {
        return new Need<>(stack -> List.of(ids).contains(stack.id()), count);
    }

    @Test
    void emptySlotsAnswerNothingEvenWhenNothingIsAsked() {
        assertThat(slots.pick(List.of())).isEmpty();
    }

    @Test
    void aJobThatWonNothingIsDelivered() {
        put(null, null, ore(64), coal(64));

        assertThat(slots.add(List.of())).isTrue();
    }

    @Test
    void neverTakesFromTheOutputSlots() {
        put(null, null, ore(5), null);

        assertThat(slots.take(List.of(ore(1)))).isFalse();
        assertThat(slots.pick(List.of(new Need<>(ore(1)::equals, 1)))).isEmpty();
    }

    @Test
    void fillsAStackBeforeItUsesAnEmptyOutputSlot() {
        put(null, null, null, bar(9));

        assertThat(slots.add(List.of(bar(3)))).isTrue();

        assertThat(stored).containsExactly(null, null, bar(2), bar(10));
    }

    @Test
    void twoResultsCannotShareTheLastEmptySlot() {
        put(null, null, bar(10), null);

        assertThat(slots.fits(List.of(ore(1), coal(1)))).isFalse();
        assertThat(slots.add(List.of(ore(1), coal(1)))).isFalse();

        assertThat(stored).containsExactly(null, null, bar(10), null);
    }

    @Test
    void checkingWhetherResultsFitChangesNothing() {
        assertThat(slots.fits(List.of(bar(20)))).isTrue();
        assertThat(slots.fits(List.of(bar(21)))).isFalse();

        assertThat(stored).containsOnlyNulls();
    }

    @Test
    void picksTheRealItemsForAGeneralNeedAndLeavesThemInPlace() {
        put(ore(1), coal(2), null, null);

        assertThat(slots.pick(List.of(new Need<>(stack -> true, 2)))).contains(List.of(ore(1), coal(1)));

        assertThat(stored).containsExactly(ore(1), coal(2), null, null);
    }

    @Test
    void doesNotCountTheSameItemForTwoNeeds() {
        put(ore(1), null, null, null);
        Need<Stack> anything = new Need<>(stack -> true, 1);

        assertThat(slots.pick(List.of(anything, anything))).isEmpty();
    }

    private void put(Stack... stacks) {
        System.arraycopy(stacks, 0, stored, 0, stored.length);
    }

    private static Stack ore(int count) {
        return new Stack("ore", count);
    }

    private static Stack coal(int count) {
        return new Stack("coal", count);
    }

    private static Stack bar(int count) {
        return new Stack("bar", count);
    }

    private final class Stored implements ItemSlots.Store<Stack> {

        @Override
        public Stack get(int slot) {
            return stored[slot];
        }

        @Override
        public void set(int slot, Stack stack) {
            stored[slot] = stack;
        }
    }

    /** Every item stacks up to ten. */
    static final class Items implements ItemStacks<Stack> {

        @Override
        public String id(Stack stack) {
            return stack.id();
        }

        @Override
        public String filterId(Stack stack) {
            return stack.id().equals("bucket_water") ? "sciencecore:water" : stack.id();
        }

        @Override
        public int count(Stack stack) {
            return stack.count();
        }

        @Override
        public Stack withCount(Stack stack, int count) {
            return new Stack(stack.id(), count);
        }

        @Override
        public int maxCount(Stack stack) {
            return 10;
        }

        @Override
        public boolean same(Stack one, Stack other) {
            return one.id().equals(other.id());
        }

        @Override
        public Object write(Stack stack) {
            return Arrays.asList(stack.id(), stack.count());
        }

        @Override
        public Stack read(Object saved) {
            throw new UnsupportedOperationException();
        }
    }
}
