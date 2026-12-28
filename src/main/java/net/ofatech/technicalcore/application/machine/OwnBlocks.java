package net.ofatech.technicalcore.application.machine;

import com.google.auto.service.AutoService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import net.ofatech.controlcore.api.SettingsApi;
import net.ofatech.controlcore.domain.model.settings.SettingDefinition;
import net.ofatech.controlcore.domain.model.settings.SettingType;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.sciencecore.domain.science.Calculations;
import net.ofatech.sciencecore.domain.science.Unit;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.component.FeatureModule;
import net.ofatech.technicalcore.application.component.ModuleContext;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.liquid.ContentEnergy;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.DiggerType;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.ports.mods.MaterialValues;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rotation.Engine;
import net.ofatech.technicalcore.domain.rotation.LineSpeed;
import net.ofatech.technicalcore.domain.signal.SignalType;

/** The blocks we ship. They use the same lists as any addon. The storage crate has no rules, so it needs no entry. */
@AutoService(FeatureModule.class)
public final class OwnBlocks implements FeatureModule {
    static final String TANK = "technicalcore:tank";

    public static final String MOD = "technicalcore";

    private static final List<String> ORE_METALS = List.of(
            "Adamantite", "Cobalt", "Copper", "Gold", "Iron", "Mithril", "Onyxium", "Prisma", "Silver", "Thorium");

    /** The woods Hytale's Builders bench saws into planks; it picks the trunks of each by their resource type. */
    private static final List<String> PLANK_WOODS = List.of(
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
            "Tropicalwood");

    /** Far above any sensible value, and low enough that a line of such blocks cannot overflow. */
    private static final int MOST = 1_000_000_000;

    /** How long one press turns the hand crank. */
    private static final int CRANK_MILLIS = 2_000;

    private static final int SECOND_TIER = 4;

    private static final int FIREBOX_CELSIUS = 600;
    private static final int HIGH_HEAT_CELSIUS = 1_600;
    private static final int LAVA_CELSIUS = 700;
    private static final int BOILER_CELSIUS = 120;
    /** A game rule: how warm the cold water is that a boiler takes in. */
    private static final int BOILER_WATER_CELSIUS = 15;

    private static final int ENGINE_GRAMS = 1_000;
    public static final String STEAM = "sciencecore:steam";
    private static final int HEATER_CELSIUS = 600;

    private final AddonLists lists;
    private final SettingsApi settings;
    private final MaterialValues materials;
    private static final Text CATEGORY_TEXT = Text.key("technicalcore.settings.category", "Machines and electricity");
    private static final Text RESTART_TEXT = Text.key(
            "technicalcore.settings.restart",
            "Works after the next restart. Energy already stored above a lower limit is kept.");
    private static final Text CONVERTER_TEXT = Text.key(
            "technicalcore.settings.converter_restart",
            "Works after the next restart. A converter with more power holds more energy, and loses more of it when it breaks.");

    private final List<Subscription> added = new ArrayList<>();
    private final Map<String, List<Subscription>> smelted = new HashMap<>();
    private boolean stopped;
    /** Logged once when ScienceCore cannot be read or a value is missing. */
    private Log log = new Log() {
        @Override
        public void debug(String message) {}

        @Override
        public void info(String message) {}

        @Override
        public void warn(String message) {}

        @Override
        public void error(String message, Throwable cause) {}
    };

    public OwnBlocks(AddonLists lists, SettingsApi settings, MaterialValues materials) {
        this.lists = lists;
        this.settings = settings;
        this.materials = materials;
    }

    /** Reads the settings once, so all blocks of a kind follow the same numbers until the next restart. */
    @Override
    public void setup(ModuleContext context) {
        if (context != null) {
            this.log = context.log();
        }
        settings.setModName(MOD, "TechnicalCore");
        int generatorWatts = number("generator-watts", 1_000, MOST, "Generator: power (W)");
        int fuelLitres =
                number("fuel-tank-litres", 10, MOST, "Engine, generator and firebox: liquid fuel they hold (L)");
        int cableJoules = number("cable-joules", 1_000, MOST, "Cable: energy it holds (J)");
        int cableWatts = number("cable-watts", 10_000, MOST, "Cable: power it carries (W)");
        int batteryJoules = number("battery-joules", 1_000_000, MOST, "Battery: energy it holds (J)");
        int batteryWatts = number("battery-watts", 2_000, MOST, "Battery: power in or out (W)");
        int furnaceWatts = number("furnace-watts", 500, MOST, "Electric furnace: power (W)");
        int tanneryWatts = number("tannery-watts", 500, MOST, "Electric tannery: power (W)");
        int engineForce = number("engine-force", 1_000, (int) Engine.MAX_FORCE, "Engine: force (J per turn)");
        int engineSpeed = number("engine-speed", 60, LineSpeed.MAX_RPM, "Engine: top speed (turns per minute)");
        int converterForce = number(
                "converter-force", 1_000, (int) Engine.MAX_FORCE, "Converter: force (J per turn)", CONVERTER_TEXT);
        int converterSpeed = number(
                "converter-speed", 120, LineSpeed.MAX_RPM, "Converter: top speed (turns per minute)", CONVERTER_TEXT);
        int solarWatts = number("solar-watts", 200, MOST, "Solar panel: power in full sun (W)");
        int windForce = number("windmill-force", 1_000, (int) Engine.MAX_FORCE, "Windmill: force (J per turn)");
        int windSpeed = number("windmill-speed", 30, LineSpeed.MAX_RPM, "Windmill: top speed (turns per minute)");
        int wheelForce = number("water-wheel-force", 1_000, (int) Engine.MAX_FORCE, "Water wheel: force (J per turn)");
        int wheelSpeed =
                number("water-wheel-speed", 15, LineSpeed.MAX_RPM, "Water wheel: top speed (turns per minute)");
        int crankForce = number("crank-force", 200, (int) Engine.MAX_FORCE, "Hand crank: force (J per turn)");
        int crankSpeed = number("crank-speed", 30, LineSpeed.MAX_RPM, "Hand crank: top speed (turns per minute)");
        int pipeItems = number("pipe-items", 8, MOST, "Pipe: items per second for each pulling side");
        int pipeLitres = number(
                "pipe-litres",
                1_000,
                MOST / 1_000,
                "Pipe: litres of liquid or kilograms of gas per second for each pulling side");
        int tankLitres = number("tank-litres", 16_000, MOST, "Tank: liquid it holds (L)");
        var chests = settings.register(SettingDefinition.server(MOD, "pipe-pulls-from-chests", SettingType.bool(), true)
                        .named(Text.key(
                                "technicalcore.settings.pipe_pulls_from_chests", "Pipes: may take items out of chests"))
                        .describedAs(
                                Text.key(
                                        "technicalcore.settings.pipe_chests_help",
                                        "Works at once. Chests have no owner, so a pipe at the edge of protected land can empty one inside it. Turn this off if your protection mod does not answer for pipes."))
                        .inCategory(CATEGORY_TEXT))
                .value();
        lists.pipeRules().pullFromChests(chests::get);
        int fireboxWatts = number("firebox-watts", 3_000, MOST, "Firebox: heat it makes (W)");
        int highHeatWatts = number("high-heat-firebox-watts", 3_000, MOST, "High-Heat Firebox: heat it makes (W)");
        int lavaWatts = number("lava-collector-watts", 500, MOST, "Lava collector: heat it makes (W)");
        int heatPipeJoules = number("heat-pipe-joules", 200, MOST, "Heat pipe: joules for one degree");
        int heatPipeWatts = number("heat-pipe-watts", 10_000, MOST, "Heat pipe: heat it carries (W)");
        int heatPipeLoss =
                number("heat-pipe-loss", 100, MOST, "Heat pipe: milliwatts lost for each degree above the air");
        int heaterWatts = number("heater-watts", 2_000, (int) Engine.MAX_FORCE, "Electric heater: power it takes (W)");
        int boilerWatts = number("boiler-watts", 3_000, (int) Engine.MAX_FORCE, "Boiler: heat it takes (W)");
        int steamForce =
                number("steam-engine-force", 6_000, (int) Engine.MAX_FORCE, "Steam engine: force (J per turn)");
        int steamSpeed =
                number("steam-engine-speed", 10, LineSpeed.MAX_RPM, "Steam engine: top speed (turns per minute)");
        int turbineForce = number("turbine-force", 1_500, (int) Engine.MAX_FORCE, "Steam turbine: force (J per turn)");
        int turbineSpeed =
                number("turbine-speed", 60, LineSpeed.MAX_RPM, "Steam turbine: top speed (turns per minute)");
        lists.signalReach(number("signal-reach", 16, 64, "Signals: how far a machine reaches a switch (blocks)"));
        int crusherWatts = number("crusher-watts", 500, MOST, "Crusher: power (W)");
        int crusherForce = number("crusher-force", 1_000, (int) Engine.MAX_FORCE, "Crusher: force (J per turn)");
        int alloyWatts = number("alloy-smelter-watts", 500, MOST, "Alloy smelter: power (W)");
        int smelterWatts = number("smelter-watts", 3_000, MOST, "Smelter: heat it draws (W)");
        int smelterPace = number("smelter-pace", 30, MOST, "Smelter: real heat divided by this (pace)");
        int breakerWatts = number("breaker-watts", 1_000, MOST, "Block breaker: power (W)");
        int placerWatts = number("placer-watts", 500, MOST, "Block placer: power (W)");
        int speedPercent = number("speed-percent", 50, 1_000, "Speed upgrade: extra speed (%)");
        int energyPercent = number("energy-percent", 20, 50, "Energy upgrade: energy saved (%)");
        int capacityPercent = number("capacity-percent", 100, 1_000, "Capacity upgrade: extra room (%)");
        int chancePercent = number("chance-percent", 20, 1_000, "Chance upgrade: better chances (%)");
        int jobsAdded = number("jobs-added", 1, MachineType.Tier.MAX_JOBS - 1, "Jobs upgrade: extra jobs at once");

        added.add(lists.sources()
                .add(
                        MOD,
                        MOD + ":generator",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, generatorWatts)
                                .fuelTank(fuelLitres * 1_000L)));
        added.add(lists.lines()
                .add(MOD, MOD + ":cable", 0, () -> LineType.of(PowerKind.ELECTRICITY, cableJoules, cableWatts)));
        added.add(lists.stores()
                .add(MOD, MOD + ":battery", 0, () -> StoreType.of(PowerKind.ELECTRICITY, batteryJoules, batteryWatts)));
        // The second tier carries or makes four times as much; a fuel still gives the same energy.
        added.add(lists.sources()
                .add(
                        MOD,
                        MOD + ":reinforced_generator",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, generatorWatts)
                                .fuelTank(fuelLitres * 1_000L)
                                .faster(SECOND_TIER)));
        added.add(lists.lines()
                .add(
                        MOD,
                        MOD + ":reinforced_cable",
                        0,
                        () -> LineType.of(
                                PowerKind.ELECTRICITY,
                                (long) cableJoules * SECOND_TIER,
                                (long) cableWatts * SECOND_TIER)));
        added.add(lists.stores()
                .add(
                        MOD,
                        MOD + ":reinforced_battery",
                        0,
                        () -> StoreType.of(
                                PowerKind.ELECTRICITY,
                                (long) batteryJoules * SECOND_TIER,
                                (long) batteryWatts * SECOND_TIER)));
        added.add(lists.lines()
                .add(
                        MOD,
                        MOD + ":reinforced_heat_pipe",
                        0,
                        () -> LineType.of(PowerKind.HEAT, heatPipeJoules, (long) heatPipeWatts * SECOND_TIER)
                                .loses(heatPipeLoss)));
        int wirelessWatts = number("wireless-watts", 2_000, MOST, "Power sender and receiver: power (W)");
        lists.wirelessLoss(settings.register(SettingDefinition.server(
                                MOD, "wireless-loss-percent", SettingType.integer(0, 90), 10)
                        .named(Text.key(
                                "technicalcore.settings.wireless_loss_percent", "Wireless power: lost on the way (%)"))
                        .describedAs(RESTART_TEXT)
                        .inCategory(CATEGORY_TEXT))
                .value()
                .get());
        for (String end : List.of(":power_sender", ":power_receiver")) {
            added.add(lists.stores()
                    .add(MOD, MOD + end, 0, () -> StoreType.of(PowerKind.ELECTRICITY, wirelessWatts, wirelessWatts)));
        }
        added.add(lists.machines().add(MOD, MOD + ":electric_furnace", 0, () -> machine("Furnace", furnaceWatts)));
        added.add(lists.machines().add(MOD, MOD + ":electric_tannery", 0, () -> machine("Tannery", tanneryWatts)));
        added.add(lists.machines()
                .add(
                        MOD,
                        MOD + ":crusher",
                        0,
                        () -> machine("TechnicalCore_Crusher", crusherWatts).rotation(crusherForce)));
        added.add(lists.machines()
                .add(MOD, MOD + ":alloy_smelter", 0, () -> machine("TechnicalCore_Alloy_Smelter", alloyWatts)));
        added.add(lists.machines()
                .add(
                        MOD,
                        MOD + ":smelter",
                        0,
                        () -> MachineType.of(
                                        "TechnicalCore_Smelter",
                                        List.of(MachineType.Tier.of(buffer(smelterWatts), smelterWatts, Map.of())),
                                        0)
                                .power(PowerKind.HEAT)));
        added.add(recipe("cobble_to_gravel", "TechnicalCore_Crusher", 2_000, "Soil_Gravel", 1, "Rock_Stone_Cobble"));
        added.add(recipe("gravel_to_sand", "TechnicalCore_Crusher", 2_000, "Soil_Sand", 1, "Soil_Gravel"));
        // Hytale's own rates: the Cooking bench takes 10 wheat for a flour, the Builders bench 1 trunk for a plank.
        added.add(recipe(
                "wheat_to_flour",
                "TechnicalCore_Crusher",
                2_000,
                new RecipeType.Ingredient("Plant_Crop_Wheat_Item", 10),
                "Ingredient_Flour"));
        for (String wood : PLANK_WOODS) {
            added.add(recipe(
                    wood.toLowerCase(Locale.ROOT) + "_planks",
                    "TechnicalCore_Crusher",
                    2_000,
                    new RecipeType.Ingredient(ItemMatch.resourceType("Wood_" + wood + "_Trunk"), 1),
                    "Wood_" + wood + "_Planks"));
        }
        for (String metal : ORE_METALS) {
            added.add(recipe(
                    "crush_" + metal.toLowerCase(Locale.ROOT) + "_ore",
                    "TechnicalCore_Crusher",
                    2_000,
                    "TechnicalCore_Crushed_" + metal + "_Ore",
                    2,
                    "Ore_" + metal));
        }
        added.add(recipe(
                "bronze",
                "TechnicalCore_Alloy_Smelter",
                5_000,
                "Ingredient_Bar_Bronze",
                2,
                "Ingredient_Bar_Copper",
                "Ingredient_Bar_Iron"));
        registerSmelterRecipes(smelterPace);
        added.add(lists.signals().add(MOD, MOD + ":switch", 0, SignalType::of));
        added.add(lists.signals().add(MOD, MOD + ":stock_sensor", 0, SignalType::stockSensor));
        added.add(lists.diggers()
                .add(
                        MOD,
                        MOD + ":block_breaker",
                        0,
                        () -> DiggerType.of(DiggerType.Action.BREAK, PowerKind.ELECTRICITY, breakerWatts, 1_000)));
        added.add(lists.diggers()
                .add(
                        MOD,
                        MOD + ":block_placer",
                        0,
                        () -> DiggerType.of(DiggerType.Action.PLACE, PowerKind.ELECTRICITY, placerWatts, 200)));
        added.add(lists.sources()
                .add(
                        MOD,
                        MOD + ":engine",
                        0,
                        () -> SourceType.turning(engineForce, engineSpeed).fuelTank(fuelLitres * 1_000L)));
        added.add(lists.sources()
                .add(
                        MOD,
                        MOD + ":solar_panel",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, solarWatts).rule(OwnRules::sun)));
        added.add(lists.sources()
                .add(
                        MOD,
                        MOD + ":windmill",
                        0,
                        () -> SourceType.turning(windForce, windSpeed).rule(OwnRules::wind)));
        added.add(lists.sources()
                .add(
                        MOD,
                        MOD + ":water_wheel",
                        0,
                        () -> SourceType.turning(wheelForce, wheelSpeed).rule(OwnRules::water)));
        added.add(lists.sources()
                .add(MOD, MOD + ":hand_crank", 0, () -> SourceType.turnedByHand(crankForce, crankSpeed, CRANK_MILLIS)));
        added.add(lists.sources()
                .add(
                        MOD,
                        MOD + ":firebox",
                        0,
                        () -> SourceType.heating(fireboxWatts, FIREBOX_CELSIUS).fuelTank(fuelLitres * 1_000L)));
        added.add(lists.sources()
                .add(MOD, MOD + ":high_heat_firebox", 0, () -> SourceType.heating(highHeatWatts, HIGH_HEAT_CELSIUS)));
        added.add(lists.sources()
                .add(
                        MOD,
                        MOD + ":lava_collector",
                        0,
                        () -> SourceType.heating(lavaWatts, LAVA_CELSIUS).rule(OwnRules::lava)));
        added.add(lists.lines()
                .add(
                        MOD,
                        MOD + ":heat_pipe",
                        0,
                        () -> LineType.of(PowerKind.HEAT, heatPipeJoules, heatPipeWatts)
                                .loses(heatPipeLoss)));
        added.add(lists.converters().add(MOD, MOD + ":converter", 0, () -> converter(converterForce, converterSpeed)));
        added.add(lists.converters()
                .add(MOD, MOD + ":electric_heater", 0, () -> ConverterType.heating(heaterWatts, HEATER_CELSIUS)));
        registerBoiling(boilerWatts);
        added.add(lists.converters()
                .add(
                        MOD,
                        MOD + ":steam_engine",
                        0,
                        () -> ConverterType.expanding(STEAM, ENGINE_GRAMS, steamForce, steamSpeed)
                                .kept(400)));
        added.add(lists.converters()
                .add(
                        MOD,
                        MOD + ":turbine",
                        0,
                        () -> ConverterType.expanding(STEAM, ENGINE_GRAMS, turbineForce, turbineSpeed)
                                .kept(500)));
        added.add(lists.pipes()
                .add(
                        MOD,
                        MOD + ":pipe",
                        0,
                        () -> PipeType.carrying(ContentKind.ITEMS, pipeItems)
                                .and(ContentKind.LIQUIDS, pipeLitres * 1_000)
                                .and(ContentKind.GASES, pipeLitres * 1_000)));
        added.add(content(ContentKind.ITEMS, "items", "", 1));
        added.add(content(ContentKind.LIQUIDS, "liquids", "L", 1_000));
        added.add(content(ContentKind.GASES, "gases", "kg", 1_000));
        added.add(lists.tanks().add(MOD, TANK, 0, () -> TankType.of(ContentKind.LIQUIDS, tankLitres * 1_000L)));
        added.add(lists.upgrades()
                .add(MOD, MOD + ":speed", 0, () -> UpgradeType.of("TechnicalCore_Upgrade_Speed", speedPercent)));
        added.add(upgrade("energy", "Energy", UpgradeType.ENERGY, -energyPercent));
        added.add(upgrade("capacity", "Capacity", UpgradeType.CAPACITY, capacityPercent));
        added.add(upgrade("chance", "Chance", UpgradeType.CHANCE, chancePercent));
        added.add(upgrade("jobs", "Jobs", UpgradeType.JOBS, jobsAdded));
    }

    private Subscription upgrade(String id, String item, String value, int by) {
        return lists.upgrades()
                .add(
                        MOD,
                        MOD + ":" + id,
                        0,
                        () -> UpgradeType.of("TechnicalCore_Upgrade_" + item).change(value, by));
    }

    private int number(String key, int byDefault, int most, String name) {
        return number(key, byDefault, most, name, RESTART_TEXT);
    }

    private int number(String key, int byDefault, int most, String name, Text description) {
        return settings.register(SettingDefinition.server(MOD, key, SettingType.integer(1, most), byDefault)
                        .named(Text.key("technicalcore.settings." + key.replace('-', '_'), name))
                        .describedAs(description)
                        .inCategory(CATEGORY_TEXT))
                .value()
                .get();
    }

    /** One second of its power, so that no step needs more than it holds. */
    private static long buffer(long watts) {
        return Math.max(1_000, watts);
    }

    @Override
    public void shutdown() {
        added.forEach(Subscription::close);
        added.clear();
        synchronized (this) {
            smelted.values().forEach(made -> made.forEach(Subscription::close));
            smelted.clear();
            stopped = true;
        }
    }

    private static ConverterType converter(int force, int topSpeed) {
        // Half a second of its power, because its buffer is lost when it breaks.
        return ConverterType.of(turningBuffer(force, topSpeed / 2), force, topSpeed);
    }

    private static long turningBuffer(int force, int topSpeed) {
        return Math.min(Engine.MAX_FORCE, buffer((long) force * topSpeed / 60));
    }

    private Subscription recipe(String id, String bench, long joules, String result, int count, String... ingredients) {
        return lists.recipes()
                .add(
                        MOD,
                        MOD + ":" + id,
                        0,
                        () -> RecipeType.of(
                                bench,
                                joules,
                                Stream.of(ingredients)
                                        .map(item -> new RecipeType.Ingredient(item, 1))
                                        .toList(),
                                List.of(new RecipeType.Result(result, count, 1_000))));
    }

    private Subscription recipe(String id, String bench, long joules, RecipeType.Ingredient ingredient, String result) {
        return lists.recipes()
                .add(
                        MOD,
                        MOD + ":" + id,
                        0,
                        () -> RecipeType.of(
                                bench, joules, List.of(ingredient), List.of(new RecipeType.Result(result, 1, 1_000))));
    }

    private Subscription recipe(
            String id, String bench, long joules, int needsHeat, String result, int count, String... ingredients) {
        return lists.recipes()
                .add(
                        MOD,
                        MOD + ":" + id,
                        0,
                        () -> RecipeType.of(
                                        bench,
                                        joules,
                                        Stream.of(ingredients)
                                                .map(item -> new RecipeType.Ingredient(item, 1))
                                                .toList(),
                                        List.of(new RecipeType.Result(result, count, 1_000)))
                                .needsHeat(needsHeat));
    }

    /**
     * A gram of steam gives back the heat that evaporating it took. The boiler also paid for warming the water, so it
     * keeps only that share. Read once, like the settings.
     */
    private void registerBoiling(int boilerWatts) {
        double evaporation = materials.evaporationPerKg(OwnRules.WATER).orElse(Double.NaN);
        double specific = materials.specificHeat(OwnRules.WATER).orElse(Double.NaN);
        double boils = materials.boilingPointKelvin(OwnRules.WATER).orElse(Double.NaN);
        double cold = Unit.CELSIUS.toSi(BOILER_WATER_CELSIUS);
        if (!usable(evaporation) || !usable(specific) || !usable(boils) || boils <= cold) {
            log.warn("Boiler: water has no usable heat values in ScienceCore, so there is no boiler or steam energy");
            return;
        }
        // kJ per kg is J per g; the warming is asked for one gram, in kg.
        int perGram = (int) Math.max(1, Math.round(evaporation));
        double warming = Calculations.get().heat().energyToWarm(0.001, specific, cold, boils);
        int kept = (int) Math.max(1, Math.round(1000 * perGram / (perGram + warming)));
        added.add(lists.contentEnergies().add(MOD, STEAM, 0, () -> ContentEnergy.of(perGram)));
        added.add(lists.converters()
                .add(
                        MOD,
                        MOD + ":boiler",
                        0,
                        () -> ConverterType.boiling(
                                        OwnRules.WATER, STEAM, boilerWatts, BOILER_CELSIUS, 1_000_000, 2_000)
                                .kept(kept)));
    }

    /** Registers the smelter recipes whose heat numbers come from ScienceCore at setup time, never copied here.
     *  If ScienceCore is not installed or lacks a metal's values, that metal is not smelted and the log says why. */
    private void registerSmelterRecipes(int pace) {
        synchronized (this) {
            stopped = false;
        }
        ORE_METALS.forEach(metal -> registerSmelted(metal, pace));
        added.add(materials.watch(changed -> ORE_METALS.stream()
                .filter(metal -> changed.equals("sciencecore:" + metal.toLowerCase(Locale.ROOT)))
                .forEach(metal -> registerSmelted(metal, pace))));
    }
    /** Replaces the two recipes of a metal. A job already running keeps the heat it started with. */
    private synchronized void registerSmelted(String metal, int pace) {
        // A change that was already running when we shut down would add recipes nobody closes.
        if (stopped) {
            return;
        }
        var made = smelted.computeIfAbsent(metal, name -> new ArrayList<>());
        made.forEach(Subscription::close);
        made.clear();
        String id = "sciencecore:" + metal.toLowerCase(Locale.ROOT);
        double warm = materials.warmPerKg(id).orElse(Double.NaN);
        double melt = materials.meltPerKg(id).orElse(Double.NaN);
        double kelvin = materials.meltingPointKelvin(id).orElse(Double.NaN);
        if (!usable(warm) || !usable(melt) || !usable(kelvin)) {
            log.warn("Smelter: " + id + " has no usable heat values in ScienceCore, so it cannot be smelted");
        } else {
            long joules = Math.max(1, Math.round((warm + melt) * 1000.0 / pace));
            int needsCelsius = (int) Math.round(Unit.CELSIUS.fromSi(kelvin));
            String bar = "Ingredient_Bar_" + metal;
            String name = metal.toLowerCase(Locale.ROOT);
            made.add(recipe(name + "_bar", "TechnicalCore_Smelter", joules, needsCelsius, bar, 1, "Ore_" + metal));
            made.add(recipe(
                    name + "_crushed_bar",
                    "TechnicalCore_Smelter",
                    joules,
                    needsCelsius,
                    bar,
                    1,
                    "TechnicalCore_Crushed_" + metal + "_Ore"));
        }
        lists.smelting(
                "technicalcore:smelter",
                pace,
                ORE_METALS.stream()
                        .filter(each -> smelted.getOrDefault(each, List.of()).isEmpty())
                        .map(each -> "Ore_" + each)
                        .toList());
    }

    private static boolean usable(double value) {
        return value > 0 && Double.isFinite(value);
    }
    /** A machine of ours with a second tier, as the electric furnace has. */
    private static MachineType machine(String bench, long watts) {
        return MachineType.of(
                bench,
                List.of(
                        MachineType.Tier.of(buffer(watts), watts, Map.of()),
                        MachineType.Tier.of(
                                buffer(2 * watts),
                                2 * watts,
                                Map.of("Ingredient_Bar_Copper", 5, "Ingredient_Bar_Iron", 5))),
                2);
    }

    private Subscription content(String id, String key, String unit, long perUnit) {
        return lists.contentKinds()
                .add(MOD, id, 0, () -> ContentKind.of("technicalcore.contents." + key, unit, perUnit));
    }
}
