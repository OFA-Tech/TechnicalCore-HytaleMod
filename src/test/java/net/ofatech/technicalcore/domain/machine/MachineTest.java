package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.ofatech.technicalcore.domain.guard.DomainException;
import org.junit.jupiter.api.Test;

class MachineTest {

    private static final long BUFFER = 1_000;
    private static final Recipe<String> SMELT = new Recipe<>(List.of("ore"), List.of("bar"), 100);

    private final FakeSlots slots = new FakeSlots(1, "ore", "ore");

    @Test
    void aJobTakesItsIngredientsWorksAndDelivers() {
        Machine<String> machine = machine(BUFFER);

        assertThat(machine.step(SMELT, slots, 60)).isEqualTo(MachineState.WORKING);
        assertThat(slots.inputs).containsExactly("ore");
        assertThat(slots.outputs).isEmpty();
        assertThat(machine.step(SMELT, slots, 60)).isEqualTo(MachineState.FINISHED);
        assertThat(slots.outputs).containsExactly("bar");
        assertThat(machine.data().energy()).isEqualTo(BUFFER - 100);
        assertThat(machine.data().job()).isNull();
    }

    @Test
    void withoutARecipeItIsIdle() {
        assertThat(machine(BUFFER).step(null, slots, 60)).isEqualTo(MachineState.IDLE);
    }

    @Test
    void aFullOutputAtTheStartUsesNothing() {
        slots.outputs.add("bar");
        Machine<String> machine = machine(BUFFER);

        assertThat(machine.step(SMELT, slots, 60)).isEqualTo(MachineState.OUTPUT_FULL);
        assertThat(slots.inputs).containsExactly("ore", "ore");
        assertThat(machine.data().energy()).isEqualTo(BUFFER);
    }

    @Test
    void aFullOutputAtTheEndKeepsTheResultInsideUntilThereIsRoom() {
        Machine<String> machine = machine(BUFFER);
        machine.step(SMELT, slots, 60);
        slots.outputs.add("bar");

        assertThat(machine.step(SMELT, slots, 60)).isEqualTo(MachineState.OUTPUT_FULL);
        assertThat(machine.step(SMELT, slots, 60)).isEqualTo(MachineState.OUTPUT_FULL);
        assertThat(machine.data().energy()).isEqualTo(BUFFER - 100);

        slots.outputs.clear();

        assertThat(machine.step(SMELT, slots, 60)).isEqualTo(MachineState.FINISHED);
        assertThat(slots.outputs).containsExactly("bar");
    }

    @Test
    void lostPowerPausesTheJobAndKeepsItsProgress() {
        Machine<String> machine = machine(70);

        machine.step(SMELT, slots, 60);
        assertThat(machine.step(SMELT, slots, 60)).isEqualTo(MachineState.WORKING);
        assertThat(machine.step(SMELT, slots, 60)).isEqualTo(MachineState.NO_POWER);
        assertThat(machine.data().job().paid()).isEqualTo(70);

        machine.receive(500);

        assertThat(machine.step(SMELT, slots, 60)).isEqualTo(MachineState.FINISHED);
        assertThat(machine.data().energy()).isEqualTo(470);
    }

    @Test
    void ingredientsThatAreGoneDoNotStartAJob() {
        slots.inputs.clear();
        Machine<String> machine = machine(BUFFER);

        assertThat(machine.step(SMELT, slots, 60)).isEqualTo(MachineState.IDLE);
        assertThat(machine.data().job()).isNull();
    }

    @Test
    void aStartedJobDoesNotNeedItsRecipeAnyMore() {
        Machine<String> machine = machine(BUFFER);
        machine.step(SMELT, slots, 60);

        assertThat(machine.step(null, slots, 60)).isEqualTo(MachineState.FINISHED);
        assertThat(slots.outputs).containsExactly("bar");
    }

    @Test
    void aSavedMachineContinuesInEveryPhase() {
        Machine<String> machine = machine(BUFFER);
        FakeSlots same = new FakeSlots(1, "ore", "ore");
        Machine<String> reloaded = machine(BUFFER);

        for (int i = 0; i < 6; i++) {
            if (i == 3) {
                slots.outputs.clear();
                same.outputs.clear();
            }
            assertThat(reloaded.step(SMELT, same, 60)).isEqualTo(machine.step(SMELT, slots, 60));
            assertThat(reloaded.data()).isEqualTo(machine.data());
            reloaded = new Machine<>(BUFFER, reloaded.data());
        }
    }

    @Test
    void theBufferAsksOnlyForWhatFits() {
        Machine<String> machine = machine(300);

        assertThat(machine.demand()).isEqualTo(700);
        machine.receive(700);
        assertThat(machine.demand()).isZero();
        assertThatThrownBy(() -> machine.receive(1)).isInstanceOf(DomainException.class);
        assertThat(new Machine<String>(100, data(300, null)).demand()).isZero();
    }

    @Test
    void breakingWithoutAJobGivesBackUpgradesAndWhatTheTierCost() {
        Machine<String> machine =
                new Machine<>(BUFFER, new MachineData<>(2, List.of("speed"), List.of("steel", "steel"), 400, null));

        Machine.Broken<String> broken = machine.breakUp();

        assertThat(broken.drops()).containsExactly("speed", "steel", "steel");
        assertThat(broken.energyLost()).isEqualTo(400);
    }

    @Test
    void breakingDuringAJobGivesTheIngredients() {
        Machine<String> machine = machine(BUFFER);
        machine.step(SMELT, slots, 60);

        assertThat(machine.breakUp().drops()).containsExactly("ore");
    }

    @Test
    void breakingAfterTheWorkGivesTheResult() {
        Machine<String> machine = machine(BUFFER);
        machine.step(SMELT, slots, 60);
        slots.outputs.add("bar");
        machine.step(SMELT, slots, 60);

        assertThat(machine.breakUp().drops()).containsExactly("bar");
    }

    @Test
    void aSecondBreakGivesNothingAndTheMachineStaysOff() {
        Machine<String> machine =
                new Machine<>(BUFFER, new MachineData<>(2, List.of("speed"), List.of("steel"), 9, null));
        machine.breakUp();

        assertThat(machine.breakUp().drops()).isEmpty();
        assertThat(machine.breakUp().energyLost()).isZero();
        assertThat(machine.step(SMELT, slots, 60)).isEqualTo(MachineState.BROKEN);
        assertThat(machine.demand()).isZero();
        assertThat(slots.inputs).containsExactly("ore", "ore");
    }

    @Test
    void anUpgradeGoesInOnlyWhileThereIsAFreeSlotAndComesOutOnce() {
        Machine<String> machine = machine(BUFFER);

        assertThat(machine.addUpgrade("speed", 1)).isTrue();
        assertThat(machine.addUpgrade("speed", 1)).isFalse();
        assertThat(machine.data().upgrades()).containsExactly("speed");

        assertThat(machine.removeUpgrade(0)).contains("speed");
        assertThat(machine.removeUpgrade(0)).isEmpty();
        assertThat(machine.removeUpgrade(-1)).isEmpty();
        assertThat(machine.data().upgrades()).isEmpty();
    }

    @Test
    void aHigherTierKeepsTheJobAndRemembersEverythingPaid() {
        Machine<String> machine = new Machine<>(100, data(100, null));
        machine.step(SMELT, slots, 60);
        Job<String> job = machine.data().job();

        machine.raiseTier(500, List.of("copper"));
        machine.raiseTier(900, List.of("iron"));

        assertThat(machine.data()).isEqualTo(new MachineData<>(3, List.of(), List.of("copper", "iron"), 40, job));
        assertThat(machine.demand()).isEqualTo(860);
    }

    @Test
    void aBrokenMachineTakesNoItemsThatWouldVanish() {
        Machine<String> machine = machine(BUFFER);
        machine.breakUp();

        assertThat(machine.addUpgrade("speed", 1)).isFalse();
        assertThatThrownBy(() -> machine.raiseTier(500, List.of("copper"))).isInstanceOf(DomainException.class);
    }

    @Test
    void impossibleNumbersAreRefused() {
        assertThatThrownBy(() -> new Recipe<>(List.of("ore"), List.of("bar"), 0))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> data(-1, null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Job<>(List.of(), List.of(), 10, 11)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> machine(1).step(SMELT, slots, 0)).isInstanceOf(DomainException.class);
    }

    @Test
    void randomPlayNeverCreatesOrLosesAnItem() {
        for (long seed = 1; seed <= 500; seed++) {
            Random random = new Random(seed);
            FakeSlots items = new FakeSlots(2);
            Machine<String> machine = machine(0);
            int expected = 0;
            for (int step = 1; step <= 300; step++) {
                switch (random.nextInt(6)) {
                    case 0 -> {
                        items.inputs.add("ore");
                        expected++;
                    }
                    case 1 -> expected -= items.inputs.isEmpty() ? 0 : remove(items.inputs);
                    case 2 -> expected -= items.outputs.isEmpty() ? 0 : remove(items.outputs);
                    case 3 -> machine.receive(random.nextLong(machine.demand() / 10 + 1));
                    case 4 -> machine = new Machine<>(BUFFER, machine.data());
                    default -> machine.step(SMELT, items, 1 + random.nextInt(80));
                }
                int inside = machine.data().job() == null ? 0 : 1;
                assertThat(items.inputs.size() + items.outputs.size() + inside)
                        .as("items, seed %s, step %s", seed, step)
                        .isEqualTo(expected);
            }
            assertThat(items.inputs.size()
                            + items.outputs.size()
                            + machine.breakUp().drops().size())
                    .as("items after breaking, seed %s", seed)
                    .isEqualTo(expected);
        }
    }

    private static int remove(List<String> from) {
        from.removeLast();
        return 1;
    }

    private static Machine<String> machine(long energy) {
        return new Machine<>(BUFFER, data(energy, null));
    }

    private static MachineData<String> data(long energy, Job<String> job) {
        return new MachineData<>(1, List.of(), List.of(), energy, job);
    }

    private static final class FakeSlots implements Slots<String> {
        private final int outputSlots;
        private final List<String> inputs;
        private final List<String> outputs = new ArrayList<>();

        FakeSlots(int outputSlots, String... inputs) {
            this.outputSlots = outputSlots;
            this.inputs = new ArrayList<>(List.of(inputs));
        }

        @Override
        public boolean take(List<String> ingredients) {
            if (!inputs.containsAll(ingredients)) {
                return false;
            }
            ingredients.forEach(inputs::remove);
            return true;
        }

        @Override
        public boolean fits(List<String> results) {
            return outputs.size() + results.size() <= outputSlots;
        }

        @Override
        public boolean add(List<String> results) {
            return fits(results) && outputs.addAll(results);
        }
    }
}
