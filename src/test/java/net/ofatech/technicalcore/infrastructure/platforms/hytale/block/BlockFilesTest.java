package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.MaterialQuantity;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.ofatech.technicalcore.api.AddonList;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.machine.OwnBlocks;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeSettings;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.bson.BsonArray;
import org.bson.BsonDocument;
import org.junit.jupiter.api.Test;

/** The asset files name our types, items and texts as plain text, so only a test can tie them to the code. */
class BlockFilesTest {

    private static final Path SERVER = Path.of("src/main/resources/Server");
    /** Shafts and gears have no numbers, so they are in no list. */
    private static final Set<BlockKind> PARTS =
            Set.of(BlockKind.SHAFT, BlockKind.SMALL_GEAR, BlockKind.LARGE_GEAR, BlockKind.GEARBOX, BlockKind.FUSE);

    private static final Path COMMON = Path.of("src/main/resources/Common");
    private static final List<String> LANGUAGES = List.of("en-US", "pt-BR", "es-ES");

    private final AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());
    private final Map<String, BsonDocument> items = items();

    BlockFilesTest() throws IOException {
        new OwnBlocks(lists, new FakeSettings().api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);
    }

    @Test
    void shipsOurBlocksAndTheUpgrade() {
        assertThat(items.keySet())
                .containsExactly(
                        "TechnicalCore_Alloy_Smelter",
                        "TechnicalCore_Battery",
                        "TechnicalCore_Big_Tank",
                        "TechnicalCore_Big_Tank_Casing",
                        "TechnicalCore_Block_Breaker",
                        "TechnicalCore_Block_Placer",
                        "TechnicalCore_Boiler",
                        "TechnicalCore_Cable",
                        "TechnicalCore_Collector",
                        "TechnicalCore_Converter",
                        "TechnicalCore_Crushed_Adamantite_Ore",
                        "TechnicalCore_Crushed_Cobalt_Ore",
                        "TechnicalCore_Crushed_Copper_Ore",
                        "TechnicalCore_Crushed_Gold_Ore",
                        "TechnicalCore_Crushed_Iron_Ore",
                        "TechnicalCore_Crushed_Mithril_Ore",
                        "TechnicalCore_Crushed_Onyxium_Ore",
                        "TechnicalCore_Crushed_Prisma_Ore",
                        "TechnicalCore_Crushed_Silver_Ore",
                        "TechnicalCore_Crushed_Thorium_Ore",
                        "TechnicalCore_Crusher",
                        "TechnicalCore_Electric_Furnace",
                        "TechnicalCore_Electric_Heater",
                        "TechnicalCore_Electric_Tannery",
                        "TechnicalCore_Engine",
                        "TechnicalCore_Firebox",
                        "TechnicalCore_Fuse",
                        "TechnicalCore_Gear_Large",
                        "TechnicalCore_Gear_Small",
                        "TechnicalCore_Gearbox",
                        "TechnicalCore_Generator",
                        "TechnicalCore_Hand_Crank",
                        "TechnicalCore_Heat_Pipe",
                        "TechnicalCore_High_Heat_Firebox",
                        "TechnicalCore_Lava_Collector",
                        "TechnicalCore_Pipe",
                        "TechnicalCore_Power_Receiver",
                        "TechnicalCore_Power_Sender",
                        "TechnicalCore_Radiation_Medicine",
                        "TechnicalCore_Reinforced_Battery",
                        "TechnicalCore_Reinforced_Cable",
                        "TechnicalCore_Reinforced_Generator",
                        "TechnicalCore_Reinforced_Heat_Pipe",
                        "TechnicalCore_Shaft",
                        "TechnicalCore_Smelter",
                        "TechnicalCore_Solar_Panel",
                        "TechnicalCore_Sorter",
                        "TechnicalCore_Steam_Engine",
                        "TechnicalCore_Stock_Sensor",
                        "TechnicalCore_Storage_Crate",
                        "TechnicalCore_Switch",
                        "TechnicalCore_Tank",
                        "TechnicalCore_Turbine",
                        "TechnicalCore_Upgrade_Capacity",
                        "TechnicalCore_Upgrade_Chance",
                        "TechnicalCore_Upgrade_Energy",
                        "TechnicalCore_Upgrade_Jobs",
                        "TechnicalCore_Upgrade_Speed",
                        "TechnicalCore_Water_Wheel",
                        "TechnicalCore_Windmill",
                        "TechnicalCore_Wrench");
    }

    @Test
    void theBigTankRecipeMatchesAPlainTankAndRejectsATankWithBlockMetadata() {
        assertThat(items).containsKey("TechnicalCore_Big_Tank");
        BsonDocument input = items.get("TechnicalCore_Big_Tank")
                .getDocument("Recipe")
                .getArray("Input")
                .getFirst()
                .asDocument();
        assertThat(input.getString("ItemId").getValue()).isEqualTo("TechnicalCore_Tank");
        assertThat(input.getInt32("Quantity").getValue()).isOne();
        assertThat(input).doesNotContainKey("Metadata");
        MaterialQuantity ingredient = MaterialQuantity.CODEC.decode(input, new ExtraInfo());
        assertThat(ingredient.getMetadata()).isNull();
        // The codec creates stacks without loading the item asset registry; CraftingManager matches with the same
        // server ItemStack predicate when it counts and removes these ingredient stacks.
        ItemStack plain =
                ItemStack.CODEC.decode(BsonDocument.parse("{\"Id\":\"TechnicalCore_Tank\"}"), new ExtraInfo());
        ItemStack full = ItemStack.CODEC.decode(
                BsonDocument.parse("{\"Id\":\"TechnicalCore_Tank\",\"Metadata\":{\"Saved\":{\"Amount\":1}}}"),
                new ExtraInfo());
        assertThat(ItemStack.isEquivalentType(plain, full)).isFalse();
    }

    @Test
    void neitherBigTankRecipeCanSpendAFilledMainAndDifferentAmountsCannotStack() {
        ItemStack filled = ItemStack.CODEC.decode(BsonDocument.parse("""
                        {"Id":"TechnicalCore_Big_Tank","Metadata":{"BlockHolder":{"Saved":{"Amount":1}}}}
                        """), new ExtraInfo());
        ItemStack fuller = ItemStack.CODEC.decode(BsonDocument.parse("""
                        {"Id":"TechnicalCore_Big_Tank","Metadata":{"BlockHolder":{"Saved":{"Amount":2}}}}
                        """), new ExtraInfo());
        ItemStack plain =
                ItemStack.CODEC.decode(BsonDocument.parse("{\"Id\":\"TechnicalCore_Big_Tank\"}"), new ExtraInfo());
        // Same quality, supplied explicitly so the isolated test does not need the game's asset registry.
        assertThat(ItemStack.isStackableWith(filled.withQuality(0), fuller.withQuality(0)))
                .isFalse();
        assertThat(ItemStack.isStackableWith(filled.withQuality(0), plain.withQuality(0)))
                .isFalse();
        for (String crafted : List.of("TechnicalCore_Big_Tank", "TechnicalCore_Big_Tank_Casing")) {
            for (var input : items.get(crafted).getDocument("Recipe").getArray("Input")) {
                assertThat(input.asDocument()).containsKey("ItemId");
                var id = input.asDocument().getString("ItemId");
                assertThat(id.getValue()).isNotEqualTo(filled.getItemId());
            }
        }
    }

    @Test
    void aHighHeatFireboxCostsOneFireboxAndSixIronBars() {
        BsonDocument recipe = items.get("TechnicalCore_High_Heat_Firebox").getDocument("Recipe");
        BsonArray input = recipe.getArray("Input");
        assertThat(input).hasSize(2);
        assertThat(input.get(0).asDocument().getString("ItemId").getValue()).isEqualTo("TechnicalCore_Firebox");
        assertThat(input.get(0).asDocument().getInt32("Quantity").getValue()).isEqualTo(1);
        assertThat(input.get(1).asDocument().getString("ItemId").getValue()).isEqualTo("Ingredient_Bar_Iron");
        assertThat(input.get(1).asDocument().getInt32("Quantity").getValue()).isEqualTo(6);
        assertThat(recipe.getInt32("OutputQuantity").getValue()).isEqualTo(1);
    }

    @Test
    void aSmelterCostsOneFurnaceAndSixIronBars() {
        BsonDocument recipe = items.get("TechnicalCore_Smelter").getDocument("Recipe");
        BsonArray input = recipe.getArray("Input");
        assertThat(input).hasSize(2);
        assertThat(input.get(0).asDocument().getString("ItemId").getValue()).isEqualTo("Bench_Furnace");
        assertThat(input.get(0).asDocument().getInt32("Quantity").getValue()).isEqualTo(1);
        assertThat(input.get(1).asDocument().getString("ItemId").getValue()).isEqualTo("Ingredient_Bar_Iron");
        assertThat(input.get(1).asDocument().getInt32("Quantity").getValue()).isEqualTo(6);
        assertThat(recipe.getInt32("OutputQuantity").getValue()).isEqualTo(1);
    }

    @Test
    void aFuseCostsTwoIronBarsAndOneCopperBarAndLooksDifferentWhenOpen() {
        String item = "TechnicalCore_Fuse";
        BsonDocument recipe = items.get(item).getDocument("Recipe");
        assertThat(recipe.getArray("Input")).isEqualTo(BsonDocument.parse("""
                        {"Input": [
                          {"ItemId": "Ingredient_Bar_Iron", "Quantity": 2},
                          {"ItemId": "Ingredient_Bar_Copper", "Quantity": 1}
                        ]}
                        """).getArray("Input"));
        assertThat(recipe.getInt32("OutputQuantity").getValue()).isEqualTo(1);
        BsonDocument type = blockType(item);
        assertThat(type.getDocument("State")
                        .getDocument("Definitions")
                        .getDocument("On")
                        .getString("CustomModel"))
                .isNotEqualTo(type.getString("CustomModel"));
    }

    @Test
    void everyBlockOfOursNamesATypeWeRegister() {
        Map<BlockKind, AddonList<?>> byKind = Map.of(
                BlockKind.MACHINE,
                lists.machines(),
                BlockKind.SOURCE,
                lists.sources(),
                BlockKind.STORE,
                lists.stores(),
                BlockKind.LINE,
                lists.lines(),
                BlockKind.CONVERTER,
                lists.converters(),
                BlockKind.PIPE,
                lists.pipes(),
                BlockKind.TANK,
                lists.tanks(),
                BlockKind.DIGGER,
                lists.diggers(),
                BlockKind.SIGNAL,
                lists.signals());
        Map<String, OwnBlock> own = own();

        // We ship no user of power: what a lamp or a gate does is for addons.
        assertThat(own.values())
                .extracting(OwnBlock::kind)
                .containsOnly(java.util.Arrays.stream(BlockKind.values())
                        .filter(kind -> kind != BlockKind.USER)
                        .toArray(BlockKind[]::new));
        own.forEach((id, block) -> {
            if (block.kind() == BlockKind.COLLECTOR) {
                assertThat(block.type()).as(id).isEqualTo("technicalcore:collector");
            } else if (block.kind() == BlockKind.SORTER) {
                assertThat(block.type()).as(id).isEqualTo("technicalcore:sorter");
            } else if (block.kind() == BlockKind.BIG_TANK || block.kind() == BlockKind.BIG_TANK_CASING) {
                assertThat(block.type())
                        .as(id)
                        .isEqualTo("technicalcore:" + block.kind().name().toLowerCase(java.util.Locale.ROOT));
            } else if (PARTS.contains(block.kind())) {
                assertThat(block.type()).as(id).startsWith("technicalcore:");
            } else if (block.kind() == BlockKind.SENDER || block.kind() == BlockKind.RECEIVER) {
                assertThat(lists.stores().find(block.type())).as(id).isPresent();
            } else {
                assertThat(byKind.get(block.kind()).find(block.type())).as(id).isPresent();
            }
        });
    }

    @Test
    void ourBlocksDropNothingThemselvesBecauseOurCodeDropsTheItem() {
        own().keySet()
                .forEach(id -> assertThat(blockType(id)
                                .getDocument("Gathering")
                                .getDocument("Breaking")
                                .getString("DropList")
                                .getValue())
                        .as(id)
                        .isEqualTo("Empty"));
        assertThat(blockType("TechnicalCore_Storage_Crate")
                        .getDocument("Gathering")
                        .getDocument("Breaking")
                        .containsKey("DropList"))
                .isFalse();
    }

    @Test
    void everyBlockOfOursExceptTheCableOpensOurPage() {
        own().forEach((id, block) -> {
            BsonDocument interactions = blockType(id).getDocument("Interactions", new BsonDocument());
            if (id.equals("TechnicalCore_Cable")
                    || id.equals("TechnicalCore_Reinforced_Cable")
                    || block.kind() == BlockKind.BIG_TANK_CASING) {
                assertThat(interactions).as(id).isEmpty();
                return;
            }
            if (id.equals("TechnicalCore_Switch")) {
                // Using a switch flips it; only crouching opens the page.
                BsonDocument condition = interactions
                        .getDocument("Use")
                        .getArray("Interactions")
                        .get(0)
                        .asDocument();
                assertThat(condition.getBoolean("Crouching").getValue()).isTrue();
                assertThat(condition
                                .getDocument("Next")
                                .getDocument("Page")
                                .getString("Id")
                                .getValue())
                        .isEqualTo(MachinePage.ID);
                assertThat(condition.getDocument("Failed").getDocument("Changes"))
                        .isEqualTo(BsonDocument.parse("{\"default\": \"On\", \"On\": \"default\"}"));
                return;
            }
            BsonDocument use = interactions
                    .getDocument("Use")
                    .getArray("Interactions")
                    .get(0)
                    .asDocument();
            assertThat(use.getString("Type").getValue()).as(id).isEqualTo("OpenCustomUI");
            assertThat(use.getDocument("Page").getString("Id").getValue())
                    .as(id)
                    .isEqualTo(block.kind() == BlockKind.PIPE ? PipePage.ID : MachinePage.ID);
        });
    }

    @Test
    void stockSensorUsesThePublicStockTypeAndHasAWorkbenchRecipeAndTwoLooks() {
        String item = "TechnicalCore_Stock_Sensor";
        var block = own().get(item);
        assertThat(lists.signals().find(block.type()).orElseThrow().watchesStock())
                .isTrue();
        BsonDocument type = blockType(item);
        assertThat(type.getDocument("State")
                        .getDocument("Definitions")
                        .getDocument("On")
                        .getString("CustomModel"))
                .isNotEqualTo(type.getString("CustomModel"));
        BsonDocument recipe = items.get(item).getDocument("Recipe");
        assertThat(recipe.getArray("Input")).isEqualTo(BsonDocument.parse("""
                        {"Input": [
                          {"ItemId": "Ingredient_Stick", "Quantity": 2},
                          {"ItemId": "Ingredient_Bar_Copper", "Quantity": 1},
                          {"ItemId": "Ingredient_Bar_Iron", "Quantity": 1}
                        ]}
                        """).getArray("Input"));
        assertThat(recipe.getInt32("OutputQuantity").getValue()).isEqualTo(1);
        assertThat(recipe.getArray("BenchRequirement")
                        .get(0)
                        .asDocument()
                        .getString("Id")
                        .getValue())
                .isEqualTo("Workbench");
    }

    @Test
    void containersHaveRoomForTheirInputs() {
        assertThat(capacity("TechnicalCore_Generator"))
                .isEqualTo(own().get("TechnicalCore_Generator").inputs());
        assertThat(capacity("TechnicalCore_Electric_Furnace"))
                .isGreaterThan(own().get("TechnicalCore_Electric_Furnace").inputs());
        assertThat(capacity("TechnicalCore_Engine"))
                .isEqualTo(own().get("TechnicalCore_Engine").inputs());
        assertThat(capacity("TechnicalCore_Storage_Crate")).isEqualTo(40);
    }

    @Test
    void everyShapeStateExists() {
        own().keySet().forEach(id -> {
            BsonDocument type = blockType(id);
            BsonDocument states =
                    type.getDocument("State", new BsonDocument()).getDocument("Definitions", new BsonDocument());
            type.getDocument("ConnectedBlockRuleSet", new BsonDocument())
                    .getDocument("TemplatedShapes", new BsonDocument())
                    .values()
                    .forEach(shape -> assertThat(
                                    shape.asDocument().getString("State").getValue())
                            .as(id)
                            .satisfiesAnyOf(
                                    state -> assertThat(state).isEqualTo("default"),
                                    state -> assertThat(states).containsKey(state)));
        });
    }

    @Test
    void everyTurningBlockHasAnAnimationForBothWays() throws IOException {
        Map<String, OwnBlock> turning = own();
        turning.values()
                .removeIf(block ->
                        !PARTS.contains(block.kind()) && !turnsAShaft(block) && block.kind() != BlockKind.CONVERTER
                                || block.kind() == BlockKind.GEARBOX
                                || block.type().equals("technicalcore:electric_heater")
                                || block.type().equals("technicalcore:boiler"));
        assertThat(turning).hasSize(11);

        for (String id : turning.keySet()) {
            BsonDocument type = blockType(id);
            BsonDocument backwards =
                    type.getDocument("State").getDocument("Definitions").getDocument(ShaftVisuals.BACKWARDS);
            BsonDocument one = turns(type);
            BsonDocument other = turns(backwards);
            String model = Files.readString(
                    COMMON.resolve(type.getString("CustomModel").getValue()));

            assertThat(one.keySet()).as(id).isEqualTo(other.keySet()).hasSize(1);
            assertThat(model).as(id).contains("\"name\": \"" + one.getFirstKey() + "\"");
            assertThat(one).as(id).isNotEqualTo(other);
            assertThat(type.getBoolean("Looping").getValue()).as(id).isTrue();
            // Until the first speed arrives, and if it never does, it stands still.
            assertThat(type.getInt32("CustomModelAnimationSpeed").getValue())
                    .as(id)
                    .isZero();
        }
    }

    private boolean turnsAShaft(OwnBlock block) {
        return lists.sources()
                .find(block.type())
                .filter(source -> source.kind().equals(PowerKind.ROTATION))
                .isPresent();
    }

    /** Our blocks get nothing an addon could not have: only the class that adds them knows their names. */
    @Test
    void noOtherCodeNamesOneOfOurBlocks() throws IOException {
        List<String> types = own().values().stream().map(OwnBlock::type).toList();
        try (Stream<Path> sources = Files.walk(Path.of("src/main/java"))) {
            for (Path file : sources.filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> !path.endsWith("OwnBlocks.java"))
                    .toList()) {
                String code = Files.readString(file);
                assertThat(types).as(file.toString()).noneMatch(type -> code.contains('"' + type + '"'));
            }
        }
    }

    /** A cable looks connected only to block states the rule set names. */
    @Test
    void cablesSeeTheConverterWhicheverWayItTurns() throws IOException {
        BsonDocument rules = blockType("TechnicalCore_Converter").getDocument("ConnectedBlockRuleSet");
        BsonDocument shapes = BsonDocument.parse(Files.readString(SERVER.resolve("Item/ConnectedBlockRuleSets/"
                        + rules.getString("RuleSetId").getValue() + ".json")))
                .getDocument("Shapes");

        assertThat(rules.getDocument("TemplatedShapes").values())
                .extracting(shape -> shape.asDocument().getString("State").getValue())
                .containsExactlyInAnyOrder("default", ShaftVisuals.BACKWARDS);
        assertThat(shapes.keySet())
                .isEqualTo(rules.getDocument("TemplatedShapes").keySet());
        // Its top is the shaft side.
        shapes.values()
                .forEach(shape -> assertThat(
                                shape.asDocument().getDocument("FaceTags").keySet())
                        .containsExactlyInAnyOrder("Down", "North", "South", "East", "West"));
    }

    /** Hytale joins shapes by the name of the tag, so a shared one would join pipes to cables and to its own pipes. */
    @Test
    void pipesLookJoinedOnlyToPipes() throws IOException {
        BsonDocument rules = blockType("TechnicalCore_Pipe").getDocument("ConnectedBlockRuleSet");
        String shapes = Files.readString(SERVER.resolve(
                "Item/ConnectedBlockRuleSets/" + rules.getString("RuleSetId").getValue() + ".json"));

        assertThat(shapes).contains("TechnicalCorePipe").doesNotContain("PipeConnection");
    }

    /** Hytale takes the first pattern that matches, so this one must be first and match nothing else. */
    @Test
    void aPipeWithThreeOrMoreArmsLooksLikeAJunction() throws IOException {
        BsonDocument rules = BsonDocument.parse(
                Files.readString(SERVER.resolve("Item/ConnectedBlockRuleSets/TechnicalCore_Pipe.json")));
        BsonDocument first = rules.getArray("Patterns").get(0).asDocument();
        List<Set<String>> triples = first.getDocument("Rule").getArray("Rules").stream()
                .map(rule -> rule.asDocument().getDocument("FaceTags").keySet())
                .toList();
        List<String> faces = List.of("Up", "Down", "North", "South", "East", "West");

        assertThat(first.getDocument("Rule").getString("Type").getValue()).isEqualTo("Or");
        assertThat(first.getDocument("Rule").getArray("Rules"))
                .allMatch(rule ->
                        rule.asDocument().getString("MatchType").getValue().equals("All"));
        assertThat(first.getDocument("Output").getString("ShapeId").getValue()).isEqualTo("Junction");
        assertThat(rules.getDocument("Shapes")
                        .getDocument("Junction")
                        .getDocument("FaceTags")
                        .keySet())
                .containsExactlyInAnyOrderElementsOf(faces);
        for (int bits = 0; bits < 64; bits++) {
            int arms = bits;
            Set<String> joined = faces.stream()
                    .filter(face -> (arms >> faces.indexOf(face) & 1) == 1)
                    .collect(Collectors.toSet());
            assertThat(triples.stream().anyMatch(joined::containsAll))
                    .as(joined.toString())
                    .isEqualTo(joined.size() >= 3);
        }
    }

    private static BsonDocument turns(BsonDocument blockType) throws IOException {
        Path file = COMMON.resolve(blockType.getString("CustomModelAnimation").getValue());
        BsonDocument animation = BsonDocument.parse(Files.readString(file));
        assertThat(animation.getInt32("duration").getValue())
                .as("frames of one second")
                .isEqualTo(60);
        return animation.getDocument("nodeAnimations");
    }

    @Test
    void theUpgradeItemsAreTheOnesTheCodeExpects() {
        for (String upgrade : List.of("speed", "energy", "capacity", "chance", "jobs")) {
            assertThat(items)
                    .containsKey(lists.upgrades()
                            .find("technicalcore:" + upgrade)
                            .orElseThrow()
                            .item());
        }
    }

    @Test
    void theUpgradesLookDifferentAndOnlyTheChanceOneCannotBeCrafted() {
        Map<String, BsonDocument> upgrades = items.entrySet().stream()
                .filter(item -> item.getKey().startsWith("TechnicalCore_Upgrade_"))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        assertThat(upgrades.values())
                .extracting(item -> item.getString("Icon").getValue())
                .doesNotHaveDuplicates();
        // No recipe of ours has a chance result yet, so a crafted chance upgrade would do nothing.
        upgrades.forEach(
                (id, item) -> assertThat(item.containsKey("Recipe")).as(id).isEqualTo(!id.endsWith("_Chance")));
    }

    @Test
    void everyNameAndDescriptionIsTranslated() throws IOException {
        List<String> keys = items.values().stream()
                .map(item -> item.getDocument("TranslationProperties"))
                .flatMap(texts -> Stream.of(texts.getString("Name"), texts.getString("Description")))
                .map(text -> text.getValue())
                .toList();

        for (String language : LANGUAGES) {
            Map<String, String> texts =
                    Files.readAllLines(SERVER.resolve("Languages/" + language + "/technicalcore.lang")).stream()
                            .filter(line -> line.startsWith("items.") && line.contains(" = "))
                            .map(line -> line.split(" = ", 2))
                            .collect(Collectors.toMap(pair -> "technicalcore." + pair[0], pair -> pair[1]));
            assertThat(texts).as(language).containsOnlyKeys(keys);
            assertThat(texts.values()).as(language).noneMatch(String::isBlank);
        }
    }

    @Test
    void everyItemButTheCrushedOresAndTheChanceUpgradeCanBeCraftedAtABench() {
        items.forEach((id, item) -> {
            if (id.startsWith("TechnicalCore_Crushed_") || id.equals("TechnicalCore_Upgrade_Chance")) {
                return;
            }
            assertThat(item.containsKey("Recipe")).as(id).isTrue();
            BsonDocument recipe = item.getDocument("Recipe");
            assertThat(recipe.getArray("Input", new BsonArray())).as(id).isNotEmpty();
            assertThat(recipe.getArray("BenchRequirement", new BsonArray()))
                    .as(id)
                    .isNotEmpty();
        });
    }

    @Test
    void everyCrushedOreSmeltsIntoItsBarInAFurnace() throws IOException {
        for (String id : items.keySet()) {
            if (!id.startsWith("TechnicalCore_Crushed_")) {
                continue;
            }
            String metal = id.replace("TechnicalCore_Crushed_", "").replace("_Ore", "");
            BsonDocument smelt = BsonDocument.parse(Files.readString(
                    SERVER.resolve("Item/Recipes/TechnicalCore/TechnicalCore_Smelt_Crushed_" + metal + ".json")));

            assertThat(smelt.getArray("Input")
                            .get(0)
                            .asDocument()
                            .getString("ItemId")
                            .getValue())
                    .isEqualTo(id);
            assertThat(smelt.getDocument("PrimaryOutput").getString("ItemId").getValue())
                    .isEqualTo("Ingredient_Bar_" + metal);
            assertThat(smelt.getArray("BenchRequirement")
                            .get(0)
                            .asDocument()
                            .getString("Id")
                            .getValue())
                    .isEqualTo("Furnace");
            assertThat(lists.recipes().find("technicalcore:crush_" + metal.toLowerCase(java.util.Locale.ROOT) + "_ore"))
                    .as(id)
                    .isPresent();
        }
    }

    /**
     * Placing is the right click. Hytale gives it to an item only when its animation set is {@code Block} (the
     * {@code Item} set has the left click alone), or when the item names it.
     */
    @Test
    void everyBlockCanBePlacedByHand() {
        // Drunk on right click and not placed, as Hytale's own potions are.
        Set<String> drunk = Set.of("TechnicalCore_Radiation_Medicine");
        List<String> stuck = items.entrySet().stream()
                .filter(item -> item.getValue().containsKey("BlockType") && !drunk.contains(item.getKey()))
                .filter(item -> {
                    BsonDocument named = item.getValue().getDocument("Interactions", new BsonDocument());
                    if (named.containsKey("Secondary")) {
                        return !named.getString("Secondary").getValue().equals("Block_Secondary");
                    }
                    var animations = item.getValue().get("PlayerAnimationsId");
                    return animations == null || !animations.equals(new org.bson.BsonString("Block"));
                })
                .map(Map.Entry::getKey)
                .toList();
        assertThat(stuck).isEmpty();
    }

    private static Map<String, BsonDocument> items() throws IOException {
        Map<String, BsonDocument> found = new TreeMap<>();
        try (Stream<Path> files = Files.list(SERVER.resolve("Item/Items/TechnicalCore"))) {
            for (Path file : files.toList()) {
                found.put(
                        file.getFileName().toString().replace(".json", ""), BsonDocument.parse(Files.readString(file)));
            }
        }
        return found;
    }

    private Map<String, OwnBlock> own() {
        Map<String, OwnBlock> found = new TreeMap<>();
        items.forEach((id, item) -> {
            BsonDocument components = components(id);
            if (components.containsKey("TechnicalCoreBlock")) {
                found.put(id, OwnBlock.CODEC.decode(components.get("TechnicalCoreBlock"), new ExtraInfo()));
            }
        });
        return found;
    }

    private int capacity(String id) {
        return components(id)
                .getDocument("ItemContainerBlock")
                .getInt32("Capacity")
                .getValue();
    }

    private BsonDocument components(String id) {
        return blockType(id)
                .getDocument("BlockEntity", new BsonDocument())
                .getDocument("Components", new BsonDocument());
    }

    private BsonDocument blockType(String id) {
        return items.get(id).getDocument("BlockType", new BsonDocument());
    }
}
