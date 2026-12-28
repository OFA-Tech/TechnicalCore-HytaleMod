package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.ofatech.controlcore.domain.model.settings.SettingDefinition;
import net.ofatech.controlcore.domain.model.settings.SettingType;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.pipe.PipeUse;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeSettings;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class OwnBlocksTest {

    private final FakeSettings settings = new FakeSettings();
    private final AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());

    private static UpgradeType upgrade(String name, String value, int by) {
        return UpgradeType.of("TechnicalCore_Upgrade_" + name).change(value, by);
    }

    @Test
    void theEngineGeneratorAndFireboxHaveATenLitreFuelTankAndNothingElseDoes() {
        new OwnBlocks(lists, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);

        for (String own : java.util.List.of("engine", "generator", "firebox")) {
            assertThat(lists.sources()
                            .find("technicalcore:" + own)
                            .orElseThrow()
                            .fuelTank())
                    .isEqualTo(10_000);
        }
        for (String other : java.util.List.of("steam_engine", "lava_collector", "hand_crank")) {
            assertThat(lists.sources().find("technicalcore:" + other).map(source -> source.fuelTank()))
                    .isNotEqualTo(java.util.Optional.of(10_000L));
        }
    }

    @Test
    void theUpgradesStartAtTheirAgreedStrengthsAndTheFurnaceTakesTwo() {
        new OwnBlocks(lists, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);

        assertThat(lists.upgrades().find("technicalcore:energy")).contains(upgrade("Energy", UpgradeType.ENERGY, -20));
        assertThat(lists.upgrades().find("technicalcore:capacity"))
                .contains(upgrade("Capacity", UpgradeType.CAPACITY, 100));
        assertThat(lists.upgrades().find("technicalcore:chance")).contains(upgrade("Chance", UpgradeType.CHANCE, 20));
        assertThat(lists.upgrades().find("technicalcore:jobs")).contains(upgrade("Jobs", UpgradeType.JOBS, 1));
        assertThat(lists.machines()
                        .find("technicalcore:electric_furnace")
                        .orElseThrow()
                        .upgradeSlots())
                .isEqualTo(2);
    }

    @Test
    void theCrusherAndTheAlloySmelterWorkOnTheirOwnRecipesAndTakeUpgrades() {
        settings.values.put("technicalcore:crusher-watts", 700);
        settings.values.put("technicalcore:alloy-smelter-watts", 800);
        settings.values.put("technicalcore:crusher-force", 2_500);
        new OwnBlocks(lists, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);

        for (var own : java.util.Map.of("crusher", 700L, "alloy_smelter", 800L).entrySet()) {
            var machine = lists.machines().find("technicalcore:" + own.getKey()).orElseThrow();
            assertThat(machine.tier(1).watts()).isEqualTo(own.getValue());
            assertThat(machine.upgradeSlots()).isEqualTo(2);
        }
        assertThat(lists.machines().find("technicalcore:crusher").orElseThrow().rotationForce())
                .isEqualTo(2_500);
        List<String> crushing = Stream.of(
                        "Adamantite",
                        "Cobalt",
                        "Copper",
                        "Gold",
                        "Iron",
                        "Mithril",
                        "Onyxium",
                        "Prisma",
                        "Silver",
                        "Thorium")
                .map(metal -> "TechnicalCore_Crusher 1 Ore_" + metal + " -> 2 TechnicalCore_Crushed_" + metal + "_Ore")
                .toList();
        assertThat(recipes().stream().filter(recipe -> recipe.contains("_Ore")))
                .containsExactlyInAnyOrderElementsOf(crushing);
        // Hytale's Builders bench picks a trunk by these types, so every trunk it takes is taken here too.
        List<String> sawing = Stream.of(
                        "Blackwood",
                        "Darkwood",
                        "Deadwood",
                        "Drywood",
                        "Goldenwood",
                        "Greenwood",
                        "Hardwood",
                        "Lightwood",
                        "Redwood",
                        "Softwood",
                        "Tropicalwood")
                .map(wood -> "TechnicalCore_Crusher 1 #Wood_" + wood + "_Trunk -> 1 Wood_" + wood + "_Planks")
                .toList();
        assertThat(recipes().stream().filter(recipe -> recipe.contains("_Planks")))
                .containsExactlyInAnyOrderElementsOf(sawing);
        assertThat(recipes().stream().filter(recipe -> !recipe.contains("_Ore") && !recipe.contains("_Planks")))
                .containsExactlyInAnyOrder(
                        "TechnicalCore_Crusher 10 Plant_Crop_Wheat_Item -> 1 Ingredient_Flour",
                        "TechnicalCore_Crusher 1 Rock_Stone_Cobble -> 1 Soil_Gravel",
                        "TechnicalCore_Crusher 1 Soil_Gravel -> 1 Soil_Sand",
                        "TechnicalCore_Alloy_Smelter 1 Ingredient_Bar_Copper + 1 Ingredient_Bar_Iron"
                                + " -> 2 Ingredient_Bar_Bronze");
    }

    @Test
    void noRecipeOfOursGivesMoreMetalBarsThanItTakes() {
        new OwnBlocks(lists, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);

        for (var recipe : lists.recipes().all().values()) {
            int taken = recipe.ingredients().stream()
                    .filter(part -> part.what().toString().contains("Ingredient_Bar_"))
                    .mapToInt(part -> part.count())
                    .sum();
            int given = recipe.results().stream()
                    .filter(result -> result.what().name().startsWith("Ingredient_Bar_"))
                    .mapToInt(result -> result.count())
                    .sum();
            assertThat(given).as(recipe.toString()).isLessThanOrEqualTo(taken);
        }
    }

    private java.util.List<String> recipes() {
        return lists.recipes().all().values().stream()
                .map(recipe -> recipe.bench() + " "
                        + recipe.ingredients().stream()
                                .map(part -> part.count()
                                        + (part.what().by()
                                                        == net.ofatech.technicalcore.domain.machine.ItemMatch.By
                                                                .RESOURCE_TYPE
                                                ? " #"
                                                : " ")
                                        + part.what().name())
                                .collect(java.util.stream.Collectors.joining(" + "))
                        + " -> "
                        + recipe.results().stream()
                                .map(result ->
                                        result.count() + " " + result.what().name())
                                .collect(java.util.stream.Collectors.joining(" + ")))
                .toList();
    }

    @Test
    void adminsChangeTheNumbersOfOurBlocks() {
        settings.values.put("technicalcore:generator-watts", 2_500);
        settings.values.put("technicalcore:cable-joules", 7);
        settings.values.put("technicalcore:cable-watts", 8);
        settings.values.put("technicalcore:battery-joules", 9);
        settings.values.put("technicalcore:battery-watts", 10);
        settings.values.put("technicalcore:furnace-watts", 3_000);
        settings.values.put("technicalcore:speed-percent", 75);
        settings.values.put("technicalcore:energy-percent", 30);
        settings.values.put("technicalcore:capacity-percent", 250);
        settings.values.put("technicalcore:chance-percent", 40);
        settings.values.put("technicalcore:jobs-added", 3);
        settings.values.put("technicalcore:engine-force", 3_000);
        settings.values.put("technicalcore:engine-speed", 120);
        settings.values.put("technicalcore:converter-force", 11);
        settings.values.put("technicalcore:converter-speed", 12);
        settings.values.put("technicalcore:pipe-items", 13);
        settings.values.put("technicalcore:pipe-litres", 14);
        settings.values.put("technicalcore:tank-litres", 15);
        settings.values.put("technicalcore:firebox-watts", 16);
        settings.values.put("technicalcore:high-heat-firebox-watts", 16);
        settings.values.put("technicalcore:lava-collector-watts", 17);
        settings.values.put("technicalcore:heat-pipe-joules", 18);
        settings.values.put("technicalcore:heat-pipe-watts", 19);
        settings.values.put("technicalcore:heat-pipe-loss", 20);
        settings.values.put("technicalcore:heater-watts", 21);
        settings.values.put("technicalcore:boiler-watts", 22);
        settings.values.put("technicalcore:steam-engine-force", 5_000);
        settings.values.put("technicalcore:steam-engine-speed", 23);
        settings.values.put("technicalcore:turbine-force", 1_200);
        settings.values.put("technicalcore:turbine-speed", 24);

        settings.values.put("technicalcore:fuel-tank-litres", 25);
        settings.values.put("technicalcore:tannery-watts", 700);
        settings.values.put("technicalcore:solar-watts", 25);
        settings.values.put("technicalcore:windmill-force", 26);
        settings.values.put("technicalcore:windmill-speed", 27);
        settings.values.put("technicalcore:water-wheel-force", 28);
        settings.values.put("technicalcore:water-wheel-speed", 29);
        settings.values.put("technicalcore:crank-force", 31);
        settings.values.put("technicalcore:crank-speed", 32);
        settings.values.put("technicalcore:smelter-watts", 33_000);
        settings.values.put("technicalcore:breaker-watts", 34);
        settings.values.put("technicalcore:placer-watts", 35);
        settings.values.put("technicalcore:wireless-watts", 36);
        settings.values.put("technicalcore:wireless-loss-percent", 37);

        new OwnBlocks(lists, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);

        assertThat(lists.sources().find("technicalcore:generator"))
                .contains(SourceType.of(PowerKind.ELECTRICITY, 2_500)
                        .capacity(2_500)
                        .fuelTank(25_000));
        assertThat(lists.lines().find("technicalcore:cable")).contains(LineType.of(PowerKind.ELECTRICITY, 7, 8));
        assertThat(lists.stores().find("technicalcore:battery")).contains(StoreType.of(PowerKind.ELECTRICITY, 9, 10));
        MachineType furnace =
                lists.machines().find("technicalcore:electric_furnace").orElseThrow();
        assertThat(furnace.tier(1).watts()).isEqualTo(3_000);
        assertThat(furnace.tier(2).watts()).isEqualTo(6_000);
        assertThat(furnace.tier(2).capacity()).isEqualTo(6_000);
        assertThat(lists.upgrades().find("technicalcore:speed"))
                .contains(UpgradeType.of("TechnicalCore_Upgrade_Speed", 75));
        assertThat(lists.upgrades().find("technicalcore:energy")).contains(upgrade("Energy", UpgradeType.ENERGY, -30));
        assertThat(lists.upgrades().find("technicalcore:capacity"))
                .contains(upgrade("Capacity", UpgradeType.CAPACITY, 250));
        assertThat(lists.upgrades().find("technicalcore:chance")).contains(upgrade("Chance", UpgradeType.CHANCE, 40));
        assertThat(lists.upgrades().find("technicalcore:jobs")).contains(upgrade("Jobs", UpgradeType.JOBS, 3));
        assertThat(lists.sources().find("technicalcore:engine"))
                .contains(SourceType.turning(3_000, 120).capacity(6_000).fuelTank(25_000));
        assertThat(lists.converters().find("technicalcore:converter")).contains(ConverterType.of(1_000, 11, 12));
        assertThat(lists.pipes().find("technicalcore:pipe"))
                .contains(PipeType.carrying(ContentKind.ITEMS, 13)
                        .and(ContentKind.LIQUIDS, 14_000)
                        .and(ContentKind.GASES, 14_000));
        assertThat(lists.tanks().find("technicalcore:tank")).contains(TankType.of(ContentKind.LIQUIDS, 15_000));
        assertThat(lists.sources().find("technicalcore:firebox"))
                .contains(SourceType.heating(16, 600).capacity(1_000).fuelTank(25_000));
        assertThat(lists.sources().find("technicalcore:high_heat_firebox"))
                .contains(SourceType.heating(16, 1_600).capacity(1_000));
        SourceType lava = lists.sources().find("technicalcore:lava_collector").orElseThrow();
        assertThat(lava.watts()).isEqualTo(17);
        assertThat(lava.celsius()).isEqualTo(700);
        assertThat(lists.lines().find("technicalcore:heat_pipe"))
                .contains(LineType.of(PowerKind.HEAT, 18, 19).loses(20));
        assertThat(lists.converters().find("technicalcore:electric_heater")).contains(ConverterType.heating(21, 600));
        assertThat(lists.converters().find("technicalcore:boiler"))
                .contains(ConverterType.boiling("sciencecore:water", "sciencecore:steam", 22, 120, 1_000_000, 2_000)
                        .kept(864));
        assertThat(lists.converters().find("technicalcore:steam_engine"))
                .contains(ConverterType.expanding("sciencecore:steam", 1_000, 5_000, 23)
                        .kept(400));
        assertThat(lists.converters().find("technicalcore:turbine"))
                .contains(ConverterType.expanding("sciencecore:steam", 1_000, 1_200, 24)
                        .kept(500));
        assertThat(lists.machines()
                        .find("technicalcore:electric_tannery")
                        .orElseThrow()
                        .tier(1)
                        .watts())
                .isEqualTo(700);
        assertThat(lists.sources()
                        .find("technicalcore:solar_panel")
                        .orElseThrow()
                        .watts())
                .isEqualTo(25);
        assertTurns("windmill", 26, 27);
        assertTurns("water_wheel", 28, 29);
        assertTurns("hand_crank", 31, 32);
        assertThat(lists.machines()
                        .find("technicalcore:smelter")
                        .orElseThrow()
                        .tier(1)
                        .watts())
                .isEqualTo(33_000);
        assertThat(lists.diggers()
                        .find("technicalcore:block_breaker")
                        .orElseThrow()
                        .watts())
                .isEqualTo(34);
        assertThat(lists.diggers()
                        .find("technicalcore:block_placer")
                        .orElseThrow()
                        .watts())
                .isEqualTo(35);
        for (String end : java.util.List.of("power_sender", "power_receiver")) {
            assertThat(lists.stores().find("technicalcore:" + end))
                    .contains(StoreType.of(PowerKind.ELECTRICITY, 36, 36));
        }
        assertThat(lists.wirelessLoss()).isEqualTo(37);
        assertThat(lists.energyValue("sciencecore:steam")).isEqualTo(2_257);
    }

    private void assertTurns(String source, long force, int topSpeed) {
        SourceType type = lists.sources().find("technicalcore:" + source).orElseThrow();
        assertThat(type.force()).as(source).isEqualTo(force);
        assertThat(type.topSpeed()).as(source).isEqualTo(topSpeed);
    }

    @Test
    void theSmelterPaceDividesTheRealHeat() {
        settings.values.put("technicalcore:smelter-pace", 3);
        // Made-up round numbers for every metal.
        net.ofatech.technicalcore.domain.ports.mods.MaterialValues metals =
                new net.ofatech.technicalcore.domain.ports.mods.MaterialValues() {
                    public Optional<Double> warmPerKg(String id) {
                        return Optional.of(100.0);
                    }

                    public Optional<Double> meltPerKg(String id) {
                        return Optional.of(50.0);
                    }

                    public Optional<Double> meltingPointKelvin(String id) {
                        return Optional.of(1_000.0);
                    }

                    public Optional<Double> evaporationPerKg(String id) {
                        return Optional.empty();
                    }

                    public Optional<Double> specificHeat(String id) {
                        return Optional.empty();
                    }

                    public Optional<Double> boilingPointKelvin(String id) {
                        return Optional.empty();
                    }
                };

        new OwnBlocks(lists, settings.api, metals).setup(null);

        assertThat(lists.recipes().find("technicalcore:iron_bar").orElseThrow().joules())
                .isEqualTo(50_000);
    }

    @Test
    void theSteamsEnergyAndWhatTheBoilerKeepsFollowScienceCoresWater() {
        new OwnBlocks(lists, settings.api, new net.ofatech.technicalcore.fakes.FakeMaterials(2000.0, 4000.0, 373.15))
                .setup(null);

        assertThat(lists.energyValue("sciencecore:steam")).isEqualTo(2_000);
        // 340 J to warm a gram from 15 degrees and 2,000 J to boil it.
        assertThat(lists.converters().find("technicalcore:boiler").orElseThrow().kept())
                .isEqualTo(855);
    }

    @Test
    void withoutWatersHeatValuesThereIsNoBoiler() {
        new OwnBlocks(lists, settings.api, new net.ofatech.technicalcore.fakes.FakeMaterials(null, 4184.0, 373.15))
                .setup(null);

        assertThat(lists.converters().find("technicalcore:boiler")).isEmpty();
        assertThat(lists.converters().find("technicalcore:turbine")).isPresent();
    }

    @Test
    void theElectricTanneryMakesHytalesTanneryRecipesAtItsOwnPower() {
        new OwnBlocks(lists, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);

        MachineType tannery =
                lists.machines().find("technicalcore:electric_tannery").orElseThrow();

        assertThat(tannery.bench()).isEqualTo("Tannery");
        assertThat(tannery.tier(1).watts()).isEqualTo(500);
        assertThat(tannery.tier(2).watts()).isEqualTo(1_000);
        assertThat(tannery.upgradeSlots()).isEqualTo(2);
    }

    @Test
    void highHeatWattsOutOfRangeIsRefused() {
        new OwnBlocks(lists, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);
        @SuppressWarnings("unchecked")
        SettingDefinition<Integer> watts =
                (SettingDefinition<Integer>) settings.registered.get("technicalcore:high-heat-firebox-watts");
        assertThat(watts).isNotNull();
        assertThat(watts.type().validate(3_000).isSuccess()).isTrue();
        assertThat(watts.type().validate(0).isFailure()).isTrue();
        assertThat(watts.type().validate(-1).isFailure()).isTrue();
        assertThat(watts.type().validate(1_000_000_001).isFailure()).isTrue();
    }

    @Test
    void everyNumberSettingRefusesWhatIsOutsideItsRange() {
        new OwnBlocks(lists, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);

        Map<String, String> ranges = new java.util.TreeMap<>();
        settings.registered.forEach((id, definition) -> {
            if (definition.type() instanceof SettingType.IntegerType type) {
                @SuppressWarnings("unchecked")
                SettingType<Integer> number = (SettingType<Integer>) definition.type();
                assertThat(number.validate(type.min() - 1).isFailure()).as(id).isTrue();
                assertThat(number.validate(type.max() + 1).isFailure()).as(id).isTrue();
                ranges.put(id.replace("technicalcore:", ""), type.min() + " to " + type.max());
            }
        });

        Map<String, String> expected = new java.util.TreeMap<>();
        for (String key : List.of(
                "generator-watts",
                "fuel-tank-litres",
                "cable-joules",
                "cable-watts",
                "battery-joules",
                "battery-watts",
                "furnace-watts",
                "tannery-watts",
                "solar-watts",
                "pipe-items",
                "tank-litres",
                "firebox-watts",
                "high-heat-firebox-watts",
                "lava-collector-watts",
                "heat-pipe-joules",
                "heat-pipe-watts",
                "heat-pipe-loss",
                "crusher-watts",
                "alloy-smelter-watts",
                "smelter-watts",
                "smelter-pace",
                "breaker-watts",
                "placer-watts",
                "wireless-watts")) {
            expected.put(key, "1 to 1000000000");
        }
        for (String key : List.of(
                "engine-force",
                "converter-force",
                "windmill-force",
                "water-wheel-force",
                "crank-force",
                "heater-watts",
                "boiler-watts",
                "steam-engine-force",
                "turbine-force",
                "crusher-force")) {
            expected.put(key, "1 to 1000000");
        }
        for (String key : List.of(
                "engine-speed",
                "converter-speed",
                "windmill-speed",
                "water-wheel-speed",
                "crank-speed",
                "steam-engine-speed",
                "turbine-speed",
                "speed-percent",
                "capacity-percent",
                "chance-percent")) {
            expected.put(key, "1 to 1000");
        }
        expected.put("pipe-litres", "1 to 1000000");
        expected.put("signal-reach", "1 to 64");
        expected.put("energy-percent", "1 to 50");
        expected.put("jobs-added", "1 to 63");
        expected.put("wireless-loss-percent", "0 to 90");
        assertThat(ranges).isEqualTo(expected);
    }

    /** What is in the buffer is lost when the block breaks. */
    @Test
    void aConverterLosesAtMostAThousandJoulesUnlessAnAdminMakesItStronger() {
        new OwnBlocks(lists, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);

        assertThat(lists.converters().find("technicalcore:converter")).contains(ConverterType.of(1_000, 1_000, 120));
        assertThat(lists.sources().find("technicalcore:engine"))
                .contains(SourceType.turning(1_000, 60).capacity(1_000).fuelTank(10_000));
    }

    @Test
    void theReachOfASwitchIsTheServersSetting() {
        settings.values.put("technicalcore:signal-reach", 3);

        new OwnBlocks(lists, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);

        assertThat(lists.signalReach()).isEqualTo(3);
    }

    @Test
    void everyValueASettingAllowsMakesAWorkingBlock() {
        new OwnBlocks(lists, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);
        assertThat(settings.registered).hasSize(50);

        for (boolean highest : new boolean[] {false, true}) {
            settings.registered.forEach((id, definition) -> settings.values.put(id, limit(definition, highest)));
            RecordingLog log = new RecordingLog();
            AddonLists fresh = new AddonLists(new FakeClashes(), log);

            new OwnBlocks(fresh, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);

            assertThat(log.lines).as("highest: " + highest).isEmpty();
            assertThat(fresh.sources().all()).hasSize(10);
            assertThat(fresh.lines().all()).hasSize(4);
            assertThat(fresh.stores().all()).hasSize(4);
            assertThat(fresh.machines().all()).hasSize(5);
            assertThat(fresh.diggers().all()).hasSize(2);
            assertThat(fresh.converters().all()).hasSize(5);
            assertThat(fresh.pipes().all()).hasSize(1);
            assertThat(fresh.tanks().all()).hasSize(1);
        }
    }

    @Test
    void theSourcesWithoutFuelFollowTheirOwnCause() {
        new OwnBlocks(lists, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);

        assertThat(reason("solar_panel")).isEqualTo("technicalcore.reason.night");
        assertThat(reason("windmill")).isEqualTo("technicalcore.reason.too_low");
        assertThat(reason("water_wheel")).isEqualTo("technicalcore.reason.no_flowing_water");
        SourceType crank = lists.sources().find("technicalcore:hand_crank").orElseThrow();
        assertThat(crank).isEqualTo(SourceType.turnedByHand(200, 30, 2_000));
    }

    @Test
    void theLavaCollectorWorksOnlyWithLavaBesideIt() {
        new OwnBlocks(lists, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);

        assertThat(reason("lava_collector")).isEqualTo("technicalcore.reason.no_lava");
        for (boolean flowing : new boolean[] {false, true}) {
            assertThat(share("lava_collector", new Surroundings.Liquid("sciencecore:lava", flowing)))
                    .isEqualTo(Share.FULL);
        }
        assertThat(share("lava_collector", new Surroundings.Liquid("sciencecore:water", false))
                        .reason())
                .isEqualTo("technicalcore.reason.no_lava");
    }

    private String reason(String source) {
        return share(source, null).reason();
    }

    private Share share(String source, Surroundings.Liquid beside) {
        Surroundings around = new Surroundings() {
            @Override
            public int daylight() {
                return 0;
            }

            @Override
            public boolean openSky() {
                return true;
            }

            @Override
            public int height() {
                return 0;
            }

            @Override
            public Optional<Liquid> liquid(Face face) {
                return Optional.ofNullable(beside).filter(liquid -> face == Face.NORTH);
            }
        };
        return lists.sources()
                .find("technicalcore:" + source)
                .flatMap(SourceType::rule)
                .orElseThrow()
                .share(new BlockView(new BlockAddress("world", new BlockPos(0, 0, 0)), null, around));
    }

    private static Object limit(SettingDefinition<?> definition, boolean highest) {
        return definition.type() instanceof SettingType.IntegerType type
                ? (Object) (highest ? type.max() : type.min())
                : (Object) highest;
    }

    @Test
    void theSwitchForChestsIsOnAndWorksWithoutARestart() {
        PipeUse chest = new PipeUse(null, new BlockAddress("world", new BlockPos(0, 0, 0)));
        new OwnBlocks(lists, settings.api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);
        assertThat(lists.pipeRules().allows(chest, false, true)).isTrue();

        settings.values.put("technicalcore:pipe-pulls-from-chests", false);
        assertThat(lists.pipeRules().allows(chest, false, true)).isFalse();
    }
}
