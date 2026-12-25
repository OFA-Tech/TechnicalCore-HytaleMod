package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.save.SaveFormat;
import net.ofatech.technicalcore.domain.save.SavedData;
import org.junit.jupiter.api.Test;

class MachineFormatsTest {

    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 2));
    private static final SaveFormat<MachineBlock<MachineData<String>>> MACHINE =
            MachineFormats.machine(item -> "saved " + item, saved -> ((String) saved).substring("saved ".length()));

    @Test
    void aMachineIsReadBackInEveryPhaseOfAJob() {
        for (Job<String> job : Arrays.asList(null, job(0), job(40), job(100))) {
            MachineBlock<MachineData<String>> block = new MachineBlock<>(
                    "mymod:crusher",
                    new Access(OWNER, true),
                    new MachineData<>(2, List.of("speed"), List.of("steel", "steel"), 400, one(job)));

            assertThat(MACHINE.read(MACHINE.write(block)).value().value()).isEqualTo(block);
        }
    }

    @Test
    void aMachineWithoutAnOwnerIsReadBack() {
        MachineBlock<Long> battery = new MachineBlock<>("TechnicalCore:battery", Access.NOBODY, 5_000L);

        assertThat(MachineFormats.BATTERY
                        .read(MachineFormats.BATTERY.write(battery))
                        .value()
                        .value())
                .isEqualTo(battery);
    }

    @Test
    void aGeneratorIsReadBack() {
        MachineBlock<GeneratorData> block = new MachineBlock<>(
                "TechnicalCore:generator", new Access(OWNER, false), new GeneratorData(4_000, 700, 30));

        assertThat(MachineFormats.GENERATOR
                        .read(MachineFormats.GENERATOR.write(block))
                        .value()
                        .value())
                .isEqualTo(block);
    }

    @Test
    void closedFacesAreReadBack() {
        MachineBlock<Long> battery =
                new MachineBlock<>("a:b", new Access(OWNER, false), Set.of(Face.UP, Face.NORTH), 5L);

        assertThat(MachineFormats.BATTERY
                        .read(MachineFormats.BATTERY.write(battery))
                        .value()
                        .value())
                .isEqualTo(battery);
    }

    @Test
    void aBlockWithEveryFaceOpenSavesNothingAboutFaces() {
        SavedData saved = MachineFormats.BATTERY.write(new MachineBlock<>("a:b", Access.NOBODY, 5L));

        assertThat(saved.values()).doesNotContainKey("Closed");
        assertThat(MachineFormats.BATTERY.read(saved).value().value().closed()).isEmpty();
    }

    @Test
    void smallNumbersMayComeBackAsIntegers() {
        SavedData saved = new SavedData(1, Map.of("Type", "a:b", "Private", false, "Energy", 12));

        assertThat(MachineFormats.BATTERY.read(saved).value().value().data()).isEqualTo(12L);
    }

    @Test
    void impossibleNumbersKeepTheDataUntouched() {
        Map<String, Object> values = new HashMap<>(MachineFormats.BATTERY
                .write(new MachineBlock<>("a:b", Access.NOBODY, 1L))
                .values());
        values.put("Energy", -1L);
        SavedData saved = new SavedData(1, values);

        assertThat(MachineFormats.BATTERY.read(saved).value().error().code()).isEqualTo("Save.Broken");
        assertThat(MachineFormats.BATTERY.read(saved).saved()).isEqualTo(saved);
    }

    @Test
    void aMachineWhoseAddonIsMissingStopsAndKeepsEverything() {
        MachineBlock<MachineData<String>> block = new MachineBlock<>(
                "gone:crusher",
                new Access(OWNER, false),
                new MachineData<>(2, List.of("speed"), List.of("steel"), 400, List.of(job(40))));
        SavedData saved = MACHINE.write(block);

        Machine<String> machine =
                Machine.withoutType(MACHINE.read(saved).value().value().data());

        assertThat(machine.step(null, null, 60)).isEqualTo(MachineState.TYPE_MISSING);
        assertThat(machine.demand()).isZero();
        assertThat(MACHINE.write(new MachineBlock<>(block.type(), block.access(), machine.data())))
                .isEqualTo(saved);
    }

    @Test
    void breakingAMachineWhoseAddonIsMissingStillGivesItsItemsOnce() {
        Machine<String> machine =
                Machine.withoutType(new MachineData<>(2, List.of("speed"), List.of("steel"), 400, List.of(job(40))));

        assertThat(machine.breakUp()).isEqualTo(new Machine.Broken<>(List.of("speed", "steel", "ore"), 400));
        assertThat(machine.breakUp().drops()).isEmpty();
        assertThat(machine.step(null, null, 60)).isEqualTo(MachineState.BROKEN);
    }

    @Test
    void aMachineSavedWithOneJobBeforeSeveralWereAllowedKeepsIt() {
        var format = MachineFormats.machine((String item) -> item, item -> (String) item);
        var old = new SavedData(
                1,
                java.util.Map.of(
                        "Type",
                        "test:furnace",
                        "Private",
                        false,
                        "Tier",
                        1,
                        "Upgrades",
                        List.of(),
                        "PaidForTier",
                        List.of(),
                        "Energy",
                        5L,
                        "Job",
                        java.util.Map.of(
                                "Ingredients",
                                List.of("ore"),
                                "Results",
                                List.of("bar"),
                                "Joules",
                                100L,
                                "Paid",
                                40L)));

        assertThat(format.read(old).value().value().data().jobs())
                .containsExactly(new Job<>(List.of("ore"), List.of("bar"), 100, 40));
    }

    @Test
    void aDamagedChanceListKeepsTheDataUntouched() {
        SavedData good = MACHINE.write(new MachineBlock<>(
                "a:b",
                Access.NOBODY,
                new MachineData<>(
                        1,
                        List.of(),
                        List.of(),
                        0,
                        List.of(new Job<>(List.of("ore"), List.of("bar"), 100, 40, List.of(500))))));
        assertThat(MACHINE.read(good).value().value().data().jobs().getFirst().chances())
                .containsExactly(500);
        @SuppressWarnings("unchecked")
        Map<String, Object> job =
                (Map<String, Object>) ((List<Object>) good.values().get("Jobs")).getFirst();

        // wrong size, wrong type of entry, and paid in full but not rolled
        for (Map<String, Object> damage : List.of(
                Map.<String, Object>of("Chances", List.of(500, 500)),
                Map.<String, Object>of("Chances", List.of("half")),
                Map.<String, Object>of("Paid", 100L))) {
            Map<String, Object> broken = new HashMap<>(job);
            broken.putAll(damage);
            Map<String, Object> values = new HashMap<>(good.values());
            values.put("Jobs", List.of(broken));
            SavedData saved = new SavedData(1, values);

            assertThat(MACHINE.read(saved).value().error().code())
                    .as("%s", damage)
                    .isEqualTo("Save.Broken");
            assertThat(MACHINE.read(saved).saved()).isEqualTo(saved);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void aDamagedWorthIsNotReadAsNothing() {
        SavedData good = MACHINE.write(new MachineBlock<>(
                "a:b",
                Access.NOBODY,
                new MachineData<>(
                        1,
                        List.of(),
                        List.of(),
                        0,
                        List.of(new Job<>(
                                List.of("ore"),
                                List.of("bar"),
                                100,
                                40,
                                List.of(),
                                List.of(),
                                List.of(new net.ofatech.technicalcore.domain.liquid.MachineTanks.Output(
                                        "test:liquids",
                                        new net.ofatech.technicalcore.domain.liquid.TankData("test:steam", 3, 2))))))));
        Map<String, Object> job =
                (Map<String, Object>) ((List<Object>) good.values().get("Jobs")).getFirst();
        Map<String, Object> made = new HashMap<>((Map<String, Object>) ((List<Object>) job.get("Made")).getFirst());
        made.put("Worth", "much");
        Map<String, Object> broken = new HashMap<>(job);
        broken.put("Made", List.of(made));
        Map<String, Object> values = new HashMap<>(good.values());
        values.put("Jobs", List.of(broken));

        assertThat(MACHINE.read(new SavedData(good.version(), values))
                        .value()
                        .error()
                        .code())
                .isEqualTo("Save.Broken");

        var tank = net.ofatech.technicalcore.domain.liquid.TankData.FORMAT;
        Map<String, Object> inTank =
                new HashMap<>(Map.of("Type", "a:b", "Private", false, "Content", "test:steam", "Amount", 3L));
        assertThat(tank.read(new SavedData(1, inTank)).value().value().data().worth())
                .isZero();
        inTank.put("Worth", "much");
        assertThat(tank.read(new SavedData(1, inTank)).value().error().code()).isEqualTo("Save.Broken");
    }

    private static Job<String> job(long paid) {
        return new Job<>(List.of("ore"), List.of("bar"), 100, paid);
    }

    private static <S> List<Job<S>> one(Job<S> job) {
        return job == null ? List.of() : List.of(job);
    }
}
