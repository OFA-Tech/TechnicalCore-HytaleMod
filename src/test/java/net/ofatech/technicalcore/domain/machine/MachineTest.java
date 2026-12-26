package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.liquid.MachineTanks;
import net.ofatech.technicalcore.domain.liquid.Tank;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.save.SavedData;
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
        assertThat(machine.data().jobs()).isEmpty();
    }

    @Test
    void severalJobsRunAtOnceAndEachPaysItsOwn() {
        FakeSlots wide = new FakeSlots(2, "ore", "ore");
        Machine<String> machine = machine(BUFFER);

        machine.step(SMELT, wide, 60, 2);
        machine.step(SMELT, wide, 30, 2);
        assertThat(wide.inputs).isEmpty();
        assertThat(machine.data().jobs()).extracting(Job::paid).containsExactlyInAnyOrder(90L, 30L);

        machine.step(null, wide, 100, 2);
        assertThat(wide.outputs).containsExactly("bar", "bar");
        assertThat(machine.data().energy()).isEqualTo(BUFFER - 200);
    }

    @Test
    void jobsTakeTurnsWhenThereIsLittlePower() {
        FakeSlots wide = new FakeSlots(2, "ore", "ore");
        Machine<String> machine = machine(2);
        machine.step(SMELT, wide, 1, 2);
        machine.step(SMELT, wide, 1, 2);

        // The first two steps emptied most of the buffer. Now it gets less in each step than one job takes.
        machine.step(null, wide, 1_000, 2);
        for (int i = 0; i < 10; i++) {
            machine.receive(10);
            machine.step(null, wide, 60, 2);
        }

        assertThat(machine.data().jobs()).hasSize(2);
        assertThat(machine.data().jobs())
                .extracting(Job::paid)
                .allSatisfy(paid -> assertThat(paid).isGreaterThanOrEqualTo(50L));
    }

    @Test
    void noMoreJobsRunThanTheMachineWorksOn() {
        FakeSlots wide = new FakeSlots(3, "ore", "ore", "ore");
        Machine<String> machine = machine(BUFFER);

        for (int i = 0; i < 3; i++) {
            machine.step(SMELT, wide, 1, 2);
        }

        assertThat(machine.data().jobs()).hasSize(2);
        assertThat(wide.inputs).containsExactly("ore");
    }

    @Test
    void noJobStartsThatWouldNotFitBesideTheOnesRunning() {
        FakeSlots small = new FakeSlots(1, "ore", "ore");
        Machine<String> machine = machine(BUFFER);

        machine.step(SMELT, small, 10, 2);
        machine.step(SMELT, small, 10, 2);

        assertThat(machine.data().jobs()).hasSize(1);
        assertThat(small.inputs).containsExactly("ore");
    }

    @Test
    void breakingWithSeveralJobsGivesBackEachOnce() {
        FakeSlots wide = new FakeSlots(2, "ore", "ore");
        Machine<String> machine = machine(BUFFER);
        machine.step(SMELT, wide, 10, 2);
        machine.step(SMELT, wide, 10, 2);
        wide.outputs.addAll(List.of("x", "x"));
        machine.step(null, wide, 80, 2);
        assertThat(machine.data().jobs()).extracting(Job::paid).containsExactlyInAnyOrder(100L, 90L);

        assertThat(machine.breakUp().drops()).containsExactlyInAnyOrder("bar", "ore");
        assertThat(machine.breakUp().drops()).isEmpty();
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
        assertThat(machine.data().jobs().getFirst().paid()).isEqualTo(70);

        machine.receive(500);

        assertThat(machine.step(SMELT, slots, 60)).isEqualTo(MachineState.FINISHED);
        assertThat(machine.data().energy()).isEqualTo(470);
    }

    @Test
    void ingredientsThatAreGoneDoNotStartAJob() {
        slots.inputs.clear();
        Machine<String> machine = machine(BUFFER);

        assertThat(machine.step(SMELT, slots, 60)).isEqualTo(MachineState.IDLE);
        assertThat(machine.data().jobs()).isEmpty();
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
        Machine<String> machine = new Machine<>(
                BUFFER, new MachineData<>(2, List.of("speed"), List.of("steel", "steel"), 400, List.of()));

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
                new Machine<>(BUFFER, new MachineData<>(2, List.of("speed"), List.of("steel"), 9, List.of()));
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
        Job<String> job = machine.data().jobs().getFirst();

        machine.raiseTier(500, List.of("copper"));
        machine.raiseTier(900, List.of("iron"));

        assertThat(machine.data())
                .isEqualTo(new MachineData<>(3, List.of(), List.of("copper", "iron"), 40, List.of(job)));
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
        assertThatThrownBy(() -> new Recipe<>(List.of("ore"), List.of("bar"), Cable.MAX + 1))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> data(-1, null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Job<>(List.of(), List.of(), 10, 11)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> machine(1).step(SMELT, slots, 0)).isInstanceOf(DomainException.class);
    }

    @Test
    void randomPlayNeverCreatesOrLosesAnItem() {
        for (long seed = 1; seed <= 500; seed++) {
            Random random = new Random(seed);
            FakeSlots items = new FakeSlots(3);
            int jobs = 1;
            Machine<String> machine = machine(0);
            int expected = 0;
            for (int step = 1; step <= 300; step++) {
                switch (random.nextInt(9)) {
                    case 0 -> {
                        items.inputs.add("ore");
                        expected++;
                    }
                    case 1 -> expected -= items.inputs.isEmpty() ? 0 : remove(items.inputs);
                    case 2 -> expected -= items.outputs.isEmpty() ? 0 : remove(items.outputs);
                    case 3 -> machine.receive(random.nextLong(machine.demand() / 10 + 1));
                    case 4 -> machine = new Machine<>(BUFFER, machine.data());
                    case 5 -> jobs = 1 + random.nextInt(3);
                    case 6 -> items.outputSlots = random.nextInt(5);
                    case 7 -> {
                        if (random.nextInt(10) == 0) {
                            expected -= machine.breakUp().drops().size();
                            machine = machine(0);
                        }
                    }
                    default -> machine.step(SMELT, items, 1 + random.nextInt(80), jobs);
                }
                int inside = machine.data().jobs().size();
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

    @Test
    void randomPlayWithChancesGivesExactlyWhatWasRolled() {
        // Each job turns one ore into a sure "bar" and, if its one roll succeeds, one "slag" more.
        int[] chances = {1, 500, 999};
        for (long seed = 1; seed <= 500; seed++) {
            Random random = new Random(seed);
            FakeSlots items = new FakeSlots(6);
            int jobs = 1;
            Machine<String> machine = machine(0);
            int[] expected = {0};
            for (int step = 1; step <= 300; step++) {
                switch (random.nextInt(9)) {
                    case 0 -> {
                        items.inputs.add("ore");
                        expected[0]++;
                    }
                    case 1 -> expected[0] -= items.inputs.isEmpty() ? 0 : remove(items.inputs);
                    case 2 -> expected[0] -= items.outputs.isEmpty() ? 0 : remove(items.outputs);
                    case 3 -> machine.receive(random.nextLong(machine.demand() / 10 + 1));
                    case 4 -> machine = new Machine<>(BUFFER, machine.data());
                    case 5 -> jobs = 1 + random.nextInt(3);
                    case 6 -> items.outputSlots = random.nextInt(8);
                    case 7 -> {
                        if (random.nextInt(10) == 0) {
                            expected[0] -= machine.breakUp().drops().size();
                            machine = machine(0);
                        }
                    }
                    default -> {
                        // The chance asked for is one of three; a roll of 0 always succeeds, 999 never.
                        int chance = chances[random.nextInt(chances.length)];
                        Recipe<String> next = random.nextBoolean()
                                ? SMELT
                                : new Recipe<>(
                                        List.of("ore"),
                                        List.of("bar", "slag"),
                                        100,
                                        List.of(1_000, chance),
                                        new Recipe.Rank(1, 1, "slag"));
                        machine.step(next, items, 1 + random.nextInt(80), jobs, () -> {
                            boolean wins = random.nextBoolean();
                            expected[0] += wins ? 1 : 0;
                            return wins ? 0 : 999;
                        });
                    }
                }
                int inside = machine.data().jobs().stream()
                        .mapToInt(job -> job.contents().size())
                        .sum();
                assertThat(items.inputs.size() + items.outputs.size() + inside)
                        .as("items, seed %s, step %s", seed, step)
                        .isEqualTo(expected[0]);
            }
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
        return new MachineData<>(1, List.of(), List.of(), energy, one(job));
    }

    @Test
    void aJobTakesContentsWithItsItemsAndItsContentsGoToTheOutputTank() {
        Tank in = tank(new TankData(WATER, 100));
        Tank out = tank(TankData.EMPTY);
        Machine<String> machine = machine(BUFFER);

        assertThat(run(machine, wash(40, 30), slots, tanks(in, out), 100)).isEqualTo(MachineState.FINISHED);

        assertThat(in.data().amount()).isEqualTo(60);
        assertThat(out.data()).isEqualTo(new TankData(STEAM, 30));
        assertThat(slots.outputs).containsExactly("bar");
    }

    @Test
    void nothingIsTakenWithoutEveryIngredientAndContent() {
        Tank in = tank(new TankData(WATER, 39));
        Machine<String> machine = machine(BUFFER);

        run(machine, wash(40, 30), slots, tanks(in, tank(TankData.EMPTY)), 100);

        assertThat(machine.data().jobs()).isEmpty();
        assertThat(slots.inputs).containsExactly("ore", "ore");
        assertThat(in.data().amount()).isEqualTo(39);

        Tank enough = tank(new TankData(WATER, 40));
        FakeSlots none = new FakeSlots(1);
        run(machine, wash(40, 30), none, tanks(enough, tank(TankData.EMPTY)), 100);

        assertThat(machine.data().jobs()).isEmpty();
        assertThat(enough.data().amount()).isEqualTo(40);
    }

    @Test
    void aJobNeverGivesMoreEnergyThanWentIntoIt() {
        // 10 units worth 5 go in with 100 joules of power.
        Recipe<String> gain = heating(10, 151);
        Recipe<String> even = heating(10, 150);
        Tank in = tank(new TankData(WATER, 20, 5));
        Machine<String> machine = machine(BUFFER);

        run(machine, gain, slots, tanks(in, tank(TankData.EMPTY)), 100);
        assertThat(in.data().amount()).isEqualTo(20);
        assertThat(slots.inputs).containsExactly("ore", "ore");

        Tank out = tank(TankData.EMPTY);
        assertThat(run(machine, even, slots, tanks(in, out), 100)).isEqualTo(MachineState.FINISHED);
        assertThat(out.data()).isEqualTo(new TankData(STEAM, 150, 1));
    }

    @Test
    void noJobStartsWhoseContentsWouldNotFitBesideTheRunningOnes() {
        FakeSlots wide = new FakeSlots(2, "ore", "ore");
        Tank in = tank(new TankData(WATER, 100));
        MachineTanks tanks = tanks(in, new Tank(LIQUIDS, 50, TankData.EMPTY));
        Machine<String> machine = machine(BUFFER);

        run(machine, wash(40, 30), wide, tanks, 10);
        run(machine, wash(40, 30), wide, tanks, 10);

        assertThat(machine.data().jobs()).hasSize(1);
        assertThat(in.data().amount()).isEqualTo(60);
    }

    @Test
    void aFinishedJobWaitsWithItemsAndContentsUntilBothFit() {
        Tank out = new Tank(LIQUIDS, 30, TankData.EMPTY);
        MachineTanks tanks = tanks(tank(new TankData(WATER, 40)), out);
        Machine<String> machine = machine(BUFFER);
        run(machine, wash(40, 30), slots, tanks, 10);
        out.fill(WATER, 1);

        assertThat(run(machine, null, slots, tanks, 100)).isEqualTo(MachineState.OUTPUT_FULL);
        assertThat(slots.outputs).isEmpty();

        out.drain(1);
        assertThat(run(machine, null, slots, tanks, 100)).isEqualTo(MachineState.FINISHED);
        assertThat(slots.outputs).containsExactly("bar");
        assertThat(out.data()).isEqualTo(new TankData(STEAM, 30));
    }

    @Test
    void aDeliveryWhoseItemsDoNotFitLeavesTheTanksAsTheyWere() {
        Tank out = tank(TankData.EMPTY);
        MachineTanks tanks = tanks(tank(new TankData(WATER, 40)), out);
        Machine<String> machine = machine(BUFFER);
        run(machine, wash(40, 30), slots, tanks, 10);
        slots.outputs.add("bar");

        assertThat(run(machine, null, slots, tanks, 100)).isEqualTo(MachineState.OUTPUT_FULL);
        assertThat(out.data()).isEqualTo(TankData.EMPTY);
        assertThat(machine.data().jobs()).hasSize(1);
    }

    @Test
    void aSavedJobWorthMoreThanThisRunPoursExactlyThisRunsValue() {
        Tank out = tank(TankData.EMPTY);
        Machine<String> machine = machine(BUFFER);
        run(machine, heating(10, 30), slots, tanks(tank(new TankData(WATER, 20, 5)), out), 10);

        run(machine, null, slots, tanks(tank(TankData.EMPTY), out, 1), 100);

        assertThat(out.data()).isEqualTo(new TankData(STEAM, 30, 1));
    }

    @Test
    void upgradesAndTiersKeepWhatTheTanksHold() {
        var stored = List.of(new MachineTanks.Stored(true, 0, LIQUIDS, new TankData(WATER, 5)));
        Machine<String> machine =
                new Machine<>(BUFFER, new MachineData<>(1, List.of(), List.of(), 0, List.of(), stored));

        machine.addUpgrade("speed", 1);
        assertThat(machine.data().tanks()).isEqualTo(stored);
        machine.removeUpgrade(0);
        assertThat(machine.data().tanks()).isEqualTo(stored);
        machine.raiseTier(BUFFER, List.of("steel"));
        assertThat(machine.data().tanks()).isEqualTo(stored);
    }

    @Test
    void aTankIsNotSavedTwice() {
        var one = new MachineTanks.Stored(true, 0, LIQUIDS, new TankData(WATER, 5));
        var other = new MachineTanks.Stored(true, 0, LIQUIDS, new TankData(STEAM, 5));

        assertThatThrownBy(() -> new MachineData<String>(1, List.of(), List.of(), 0, List.of(), List.of(one, other)))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void machinesThatDifferOnlyInTheirTanksAreNotTheSame() {
        MachineType plain = MachineType.of("Furnace", List.of(MachineType.Tier.of(1, 1, Map.of())), 0);
        MachineType tanked = plain.tanks(List.of(new MachineType.TankSlot(true, LIQUIDS, 1)));

        assertThat(tanked).isNotEqualTo(plain);
        assertThat(plain.tanks(List.of())).isEqualTo(plain);
    }

    @Test
    void breakingGivesTheItemsBackAndLosesTheContentsOfTheJob() {
        Machine<String> machine = machine(BUFFER);
        run(machine, wash(40, 30), slots, tanks(tank(new TankData(WATER, 40)), tank(TankData.EMPTY)), 10);

        assertThat(machine.breakUp().drops()).containsExactly("ore");
    }

    @Test
    void aSavedJobKeepsItsContents() {
        var format = MachineFormats.<String>machine(item -> item, item -> (String) item);
        Job<String> job = new Job<>(
                List.of("ore"),
                List.of("bar"),
                100,
                5,
                List.of(),
                List.of(new ContentAmount(LIQUIDS, WATER, 40)),
                List.of(new MachineTanks.Output(LIQUIDS, new TankData(STEAM, 30, 2))));
        var block = new MachineBlock<>("test:washer", Access.NOBODY, java.util.Set.of(), data(0, job));

        assertThat(format.read(format.write(block)).value().value().data().jobs())
                .containsExactly(job);
    }

    @Test
    void theEnergyTakenIsWhatEachTankRecordsAndUnpricedContentsCarryNone() {
        MachineTanks tanks = new MachineTanks(
                List.of(
                        tank(new TankData(WATER, 100, 5)),
                        tank(new TankData(STEAM, 100, 3)),
                        tank(new TankData("test:mud", 100))),
                List.of(),
                content -> 1_000_000);
        List<ContentAmount> needs = List.of(
                new ContentAmount(LIQUIDS, WATER, 10),
                new ContentAmount(LIQUIDS, STEAM, 10),
                new ContentAmount(LIQUIDS, "test:mud", 10));

        assertThat(tanks.energyOf(needs)).hasValue(80);
        assertThat(tanks.take(needs)).hasValue(80);
    }

    @Test
    void aFullTankOfTheLargestSizeAndWorthStillCounts() {
        long most = 1_000_000_000_000L;
        Tank full = new Tank(LIQUIDS, most, new TankData(WATER, most, 1_000_000));

        assertThat(new MachineTanks(List.of(full), List.of(), content -> 1_000_000)
                        .take(List.of(new ContentAmount(LIQUIDS, WATER, 1_000_000_000))))
                .hasValue(1_000_000_000L * 1_000_000);
        assertThatThrownBy(() -> TankType.of(LIQUIDS, most + 1)).isInstanceOf(DomainException.class);
    }

    @Test
    void contentsStoredAtAHigherValueCountAtThisRunsValue() {
        Tank in = tank(new TankData(WATER, 20, 5));
        Machine<String> machine = machine(BUFFER);

        run(machine, heating(10, 150), slots, tanks(in, tank(TankData.EMPTY), 1), 100);

        assertThat(machine.data().jobs()).isEmpty();
        assertThat(in.data().amount()).isEqualTo(20);
    }

    @Test
    void aSavedJobPoursNoMoreThanThisRunsValue() {
        Tank out = tank(TankData.EMPTY);
        Machine<String> machine = machine(BUFFER);
        run(machine, heating(10, 30), slots, tanks(tank(new TankData(WATER, 20, 5)), out), 10);

        run(machine, null, slots, tanks(tank(TankData.EMPTY), out, 0), 100);

        assertThat(out.data()).isEqualTo(new TankData(STEAM, 30, 0));
    }

    @Test
    void contentsStayWhenTheItemsAreRefusedOrTheSlotsThrow() {
        Tank in = tank(new TankData(WATER, 40));
        MachineTanks tanks = tanks(in, tank(TankData.EMPTY));
        Machine<String> machine = machine(BUFFER);
        slots.refuses = true;
        run(machine, wash(40, 30), slots, tanks, 10);
        assertThat(in.data().amount()).isEqualTo(40);

        slots.fails = new IllegalStateException("broken slots");
        assertThatThrownBy(() -> run(machine, wash(40, 30), slots, tanks, 10)).isSameAs(slots.fails);
        assertThat(in.data().amount()).isEqualTo(40);
        assertThat(machine.data().jobs()).isEmpty();
    }

    @Test
    void aTankOfAnotherKindDoesNotGiveTheContent() {
        Tank in = tank(new TankData(WATER, 40));

        assertThat(tanks(in, tank(TankData.EMPTY)).take(List.of(new ContentAmount("test:gases", WATER, 10))))
                .isEmpty();
        assertThat(in.data().amount()).isEqualTo(40);
    }

    @Test
    void noTankIsLargerThanSavedDataHolds() {
        assertThatThrownBy(() -> new Tank(LIQUIDS, 1_000_000_000_001L, TankData.EMPTY))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void energyTooLargeToCountTakesNothing() {
        long most = 1_000_000_000_000L;
        List<Tank> full = IntStream.range(0, 10)
                .mapToObj(i -> new Tank(LIQUIDS, most, new TankData(WATER, most, 1_000_000)))
                .toList();
        MachineTanks tanks = new MachineTanks(full, List.of(), content -> 1_000_000);
        List<ContentAmount> needs = Collections.nCopies(10_000, new ContentAmount(LIQUIDS, WATER, 1_000_000_000));

        assertThat(tanks.take(needs)).isEmpty();
        assertThat(full).allMatch(tank -> tank.data().amount() == most);
    }

    @Test
    void aRecipeThatPoursMoreEnergyThanCanBeCountedNeverStarts() {
        long most = 1_000_000_000_000L;
        List<Tank> out = IntStream.range(0, 10)
                .mapToObj(i -> new Tank(LIQUIDS, most, TankData.EMPTY))
                .toList();
        Recipe<String> huge = new Recipe<>(
                List.of("ore"),
                List.of("bar"),
                100,
                List.of(),
                new Recipe.Rank(0, 0, ""),
                List.of(),
                Collections.nCopies(
                        10_000, new MachineTanks.Output(LIQUIDS, new TankData(STEAM, 1_000_000_000, 1_000_000))));
        Machine<String> machine = machine(BUFFER);

        run(machine, huge, slots, new MachineTanks(List.of(), out, content -> 1_000_000), 100);

        assertThat(machine.data().jobs()).isEmpty();
        assertThat(slots.inputs).containsExactly("ore", "ore");
    }

    @Test
    void anOutputWithoutAKindOrContentIsRefused() {
        assertThatThrownBy(() -> new MachineTanks.Output(" ", new TankData(STEAM, 1)))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new MachineTanks.Output(LIQUIDS, TankData.EMPTY))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void aDeliveredJobStaysDeliveredWhenTheNextDeliveryThrows() {
        FakeSlots wide = new FakeSlots(0, "ore", "ore");
        wide.outputSlots = 2;
        Machine<String> machine = machine(BUFFER);
        machine.step(SMELT, wide, 1, 2);
        machine.step(SMELT, wide, 1, 2);
        wide.outputSlots = 0;
        machine.step(null, wide, 100, 2);
        machine.step(null, wide, 100, 2);
        wide.outputSlots = 2;
        wide.addsBeforeFailing = 1;

        assertThatThrownBy(() -> machine.step(null, wide, 100, 2)).isInstanceOf(IllegalStateException.class);

        assertThat(wide.outputs).hasSize(1);
        assertThat(machine.data().jobs()).hasSize(1);
    }

    @Test
    void jobsThatFinishInAnotherOrderMayWaitForATankButLoseNothing() {
        // Checked as oil then water: oil takes the large tank. Delivered as water first, water takes it.
        Tank large = new Tank(LIQUIDS, 100, TankData.EMPTY);
        Tank small = new Tank(LIQUIDS, 10, TankData.EMPTY);
        MachineTanks tanks = new MachineTanks(List.of(), List.of(large, small), content -> 0);
        Job<String> water = pouring(new TankData(WATER, 10));
        Job<String> oil = pouring(new TankData("test:oil", 100));
        assertThat(tanks.fits(List.of(oil.made().getFirst(), water.made().getFirst())))
                .isTrue();
        Machine<String> machine =
                new Machine<>(BUFFER, new MachineData<>(1, List.of(), List.of(), 0, List.of(water, oil)));

        assertThat(run(machine, null, slots, tanks, 1)).isEqualTo(MachineState.FINISHED);
        assertThat(machine.data().jobs()).containsExactly(oil);

        large.drain(10);
        run(machine, null, slots, tanks, 1);
        assertThat(machine.data().jobs()).isEmpty();
        assertThat(large.data().amount()).isEqualTo(100);
    }

    private static Job<String> pouring(TankData made) {
        return new Job<>(
                List.of(), List.of(), 1, 1, List.of(), List.of(), List.of(new MachineTanks.Output(LIQUIDS, made)));
    }

    @Test
    void theStepsPowerIsNotTheRecipesPowerInTheEnergyCheck() {
        Tank out = tank(TankData.EMPTY);
        Machine<String> machine = machine(BUFFER);

        run(machine, heating(10, 101), slots, tanks(tank(new TankData(WATER, 10)), out), 1_000);

        assertThat(machine.data().jobs()).isEmpty();
    }

    @Test
    void aFreeTankWithFullSlotsStartsNothing() {
        Tank in = tank(new TankData(WATER, 40));
        slots.outputs.add("bar");

        assertThat(run(machine(BUFFER), wash(40, 30), slots, tanks(in, tank(TankData.EMPTY)), 10))
                .isEqualTo(MachineState.OUTPUT_FULL);
        assertThat(in.data().amount()).isEqualTo(40);
    }

    @Test
    void randomPlayWithContentsNeverGrowsItemsContentsOrEnergy() {
        for (long seed = 1; seed <= 500; seed++) {
            Random random = new Random(seed);
            FakeSlots items = new FakeSlots(3);
            Tank in = tank(TankData.EMPTY);
            Tank out = tank(TankData.EMPTY);
            Machine<String> machine = machine(0);
            int ore = 0;
            long energy = 0;
            for (int step = 1; step <= 300; step++) {
                long value = random.nextInt(4);
                MachineTanks tanks = tanks(in, out, value);
                switch (random.nextInt(8)) {
                    case 0 -> {
                        items.inputs.add("ore");
                        ore++;
                    }
                    case 1 -> {
                        long worth = random.nextInt(4);
                        if (in.room() >= 50) {
                            long before = in.data().amount() * in.data().worth();
                            in.fill(WATER, 50, worth);
                            energy += in.data().amount() * in.data().worth() - before;
                        }
                    }
                    case 2 -> {
                        long joules = random.nextLong(machine.demand() / 10 + 1);
                        machine.receive(joules);
                        energy += joules;
                    }
                    case 3 -> machine = new Machine<>(BUFFER, machine.data());
                    case 4 -> {
                        if (out.data().content() != null) {
                            energy -= out.data().amount() * out.data().worth();
                            out.drain(out.data().amount());
                        }
                    }
                    case 5 -> items.outputSlots = random.nextInt(5);
                    case 6 -> {
                        if (random.nextInt(10) == 0) {
                            ore -= machine.breakUp().drops().size();
                            machine = machine(0);
                        }
                    }
                    default ->
                        machine.step(
                                heating(10, 1 + random.nextInt(40)), items, tanks, 1 + random.nextInt(80), 3, () -> 0);
                }
                long inJobs = machine.data().jobs().stream()
                        // What a job pours out is only paid for once its power is.
                        .mapToLong(job -> job.made().stream()
                                        .mapToLong(made -> made.data().amount()
                                                * made.data().worth())
                                        .sum()
                                - (job.joules() - job.paid()))
                        .sum();
                long held = in.data().amount() * in.data().worth()
                        + out.data().amount() * out.data().worth()
                        + inJobs
                        + machine.data().energy();
                assertThat(items.inputs.size()
                                + items.outputs.size()
                                + machine.data().jobs().size())
                        .as("items, seed %s, step %s", seed, step)
                        .isLessThanOrEqualTo(ore);
                assertThat(held).as("energy, seed %s, step %s", seed, step).isLessThanOrEqualTo(energy);
            }
        }
    }

    @Test
    void aMachinesDataIsNewerThanWhatAnOlderJarReads() {
        var format = MachineFormats.<String>machine(item -> item, item -> (String) item);
        var block = new MachineBlock<>("test:washer", Access.NOBODY, java.util.Set.of(), data(0, null));

        assertThat(format.write(block).version()).isEqualTo(10);
    }

    @Test
    void aFinishedJobIsSavedAndDamagedContentsAreNotReadAsNothing() {
        var format = MachineFormats.<String>machine(item -> item, item -> (String) item);
        Job<String> done = pouring(new TankData(STEAM, 30, 2));
        var block = new MachineBlock<>("test:washer", Access.NOBODY, java.util.Set.of(), data(0, done));
        SavedData saved = format.write(block);

        assertThat(format.read(saved).value().value().data().jobs()).containsExactly(done);
        for (String key : List.of("Used", "Made", "Chances")) {
            Map<String, Object> values = new HashMap<>(saved.values());
            Map<String, Object> job = new HashMap<>();
            ((Map<?, ?>) ((List<?>) values.get("Jobs")).getFirst()).forEach((k, v) -> job.put((String) k, v));
            job.put(key, "damaged");
            values.put("Jobs", List.of(job));

            assertThat(format.read(new SavedData(saved.version(), values))
                            .value()
                            .isFailure())
                    .as(key)
                    .isTrue();
        }
    }

    @Test
    void aContentPouredBeforeTheItemsThrewGoesBackAndTheJobComesOnce() {
        Tank out = tank(TankData.EMPTY);
        MachineTanks tanks = tanks(tank(new TankData(WATER, 40)), out);
        Machine<String> machine = machine(BUFFER);
        run(machine, wash(40, 30), slots, tanks, 10);
        slots.addsBeforeFailing = 0;

        assertThatThrownBy(() -> run(machine, null, slots, tanks, 100)).hasMessage("broken slots");
        assertThat(out.data()).isEqualTo(TankData.EMPTY);
        assertThat(machine.data().jobs()).hasSize(1);

        run(machine, null, slots, tanks, 100);
        run(machine, null, slots, tanks, 100);

        assertThat(slots.outputs).containsExactly("bar");
        assertThat(out.data()).isEqualTo(new TankData(STEAM, 30));
        assertThat(machine.data().jobs()).isEmpty();
    }

    @Test
    void breakingAMachineWithContentsASecondTimeGivesNothing() {
        MachineTanks tanks = tanks(tank(new TankData(WATER, 80)), tank(TankData.EMPTY));
        Machine<String> machine = machine(BUFFER);
        run(machine, wash(40, 30), slots, tanks, 10);
        assertThat(machine.data().tanks()).isNotEmpty();

        assertThat(machine.breakUp().drops()).containsExactly("ore");
        assertThat(machine.data().tanks()).isEmpty();
        assertThat(machine.data().jobs()).isEmpty();
        assertThat(machine.breakUp().drops()).isEmpty();
        assertThat(machine.breakUp().energyLost()).isZero();
    }

    private static final String LIQUIDS = "technicalcore:liquids";
    private static final String WATER = "test:water";
    private static final String STEAM = "test:steam";

    private static Tank tank(TankData data) {
        return new Tank(LIQUIDS, 1_000, data);
    }

    private static MachineTanks tanks(Tank in, Tank out) {
        return tanks(in, out, 1_000_000);
    }

    private static MachineTanks tanks(Tank in, Tank out, long value) {
        return new MachineTanks(List.of(in), List.of(out), content -> value);
    }

    private static Recipe<String> wash(long water, long steam) {
        return recipe(water, new TankData(STEAM, steam));
    }

    private static Recipe<String> heating(long water, long steam) {
        return recipe(water, new TankData(STEAM, steam, 1));
    }

    private static Recipe<String> recipe(long water, TankData made) {
        return new Recipe<>(
                List.of("ore"),
                List.of("bar"),
                100,
                List.of(),
                new Recipe.Rank(0, 0, ""),
                List.of(new ContentAmount(LIQUIDS, WATER, water)),
                List.of(new MachineTanks.Output(LIQUIDS, made)));
    }

    private static MachineState run(
            Machine<String> machine, Recipe<String> next, FakeSlots slots, MachineTanks tanks, long joules) {
        return machine.step(next, slots, tanks, joules, 2, () -> 0);
    }

    private static final class FakeSlots implements Slots<String> {
        private int outputSlots;
        private final List<String> inputs;
        private final List<String> outputs = new ArrayList<>();

        FakeSlots(int outputSlots, String... inputs) {
            this.outputSlots = outputSlots;
            this.inputs = new ArrayList<>(List.of(inputs));
        }

        private boolean refuses;
        private RuntimeException fails;
        private int addsBeforeFailing = Integer.MAX_VALUE;

        @Override
        public boolean take(List<String> ingredients) {
            if (fails != null) {
                throw fails;
            }
            if (refuses) {
                return false;
            }
            List<String> left = new ArrayList<>(inputs);
            if (!ingredients.stream().allMatch(left::remove)) {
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
            if (addsBeforeFailing-- == 0) {
                throw new IllegalStateException("broken slots");
            }
            if (!fits(results)) {
                return false;
            }
            outputs.addAll(results);
            return true;
        }
    }

    private static <S> List<Job<S>> one(Job<S> job) {
        return job == null ? List.of() : List.of(job);
    }

    @Test
    void severalJobsWithChancesAndContentsAddUpAlsoWhenTheMachineBreaks() {
        int[] chances = {1, 500, 999};
        int[] most = {0};
        int brokenWhileRunning = 0;
        for (long seed = 1; seed <= 300; seed++) {
            Random random = new Random(seed);
            FakeSlots items = new FakeSlots(6);
            Tank in = tank(TankData.EMPTY);
            Tank out = tank(TankData.EMPTY);
            Machine<String> machine = machine(0);
            int jobs = 1;
            int[] ore = {0};
            long filled = 0;
            long poured = 0;
            for (int step = 1; step <= 400; step++) {
                switch (random.nextInt(9)) {
                    case 0 -> {
                        items.inputs.add("ore");
                        ore[0]++;
                    }
                    case 1 -> {
                        if (in.room() >= 50) {
                            in.fill(WATER, 50, 0);
                            filled += 50;
                        }
                    }
                    case 2 -> {
                        long amount = out.data().amount();
                        if (amount > 0) {
                            out.drain(amount);
                        }
                        poured += amount;
                    }
                    case 3 -> machine = new Machine<>(BUFFER, machine.data());
                    case 4 -> jobs = 1 + random.nextInt(3);
                    case 5 -> items.outputSlots = random.nextInt(8);
                    case 6 -> {
                        if (random.nextInt(8) == 0) {
                            brokenWhileRunning += machine.data().jobs().isEmpty() ? 0 : 1;
                            // What a broken job would have poured is lost, and nothing else is.
                            poured += machine.data().jobs().stream()
                                    .flatMap(job -> job.made().stream())
                                    .mapToLong(made -> made.data().amount())
                                    .sum();
                            ore[0] -= machine.breakUp().drops().size();
                            machine = machine(0);
                        }
                    }
                    default -> {
                        int chance = chances[random.nextInt(chances.length)];
                        Recipe<String> next = new Recipe<>(
                                List.of("ore"),
                                List.of("bar", "slag"),
                                100,
                                List.of(1_000, chance),
                                new Recipe.Rank(0, 0, ""),
                                List.of(new ContentAmount(LIQUIDS, WATER, 50)),
                                List.of(new MachineTanks.Output(LIQUIDS, new TankData(STEAM, 10))));
                        machine.step(next, items, tanks(in, out), 1 + random.nextInt(80), jobs, () -> {
                            boolean wins = random.nextBoolean();
                            ore[0] += wins ? 1 : 0;
                            return wins ? 0 : 999;
                        });
                    }
                }
                most[0] = Math.max(most[0], machine.data().jobs().size());
                int inside = machine.data().jobs().stream()
                        .mapToInt(job -> job.contents().size())
                        .sum();
                long running = machine.data().jobs().stream()
                        .flatMap(job -> job.made().stream())
                        .mapToLong(made -> made.data().amount())
                        .sum();
                assertThat(items.inputs.size() + items.outputs.size() + inside)
                        .as("items, seed %s, step %s", seed, step)
                        .isEqualTo(ore[0]);
                // Every 50 of water taken is 10 of steam, waiting, poured or lost.
                assertThat(out.data().amount() + running + poured)
                        .as("millilitres, seed %s, step %s", seed, step)
                        .isEqualTo((filled - in.data().amount()) / 5);
            }
        }
        assertThat(most[0]).isEqualTo(3);
        assertThat(brokenWhileRunning).isGreaterThan(50);
    }
}
