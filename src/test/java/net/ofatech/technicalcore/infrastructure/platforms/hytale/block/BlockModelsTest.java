package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.bson.BsonDocument;
import org.bson.BsonString;
import org.bson.BsonValue;
import org.junit.jupiter.api.Test;

class BlockModelsTest {

    private static final Path COMMON = Path.of("src/main/resources/Common");
    private static final Path ITEMS = Path.of("src/main/resources/Server/Item/Items/TechnicalCore");

    /** What we use of Hytale's own files, each looked up in the 0.8.3 Assets.zip. A new one is looked up first. */
    private static final Set<String> HYTALE = Set.of(
            "BlockTextures/Metal_Copper_Decorative.png",
            "BlockTextures/Metal_Bronze_Decorative.png",
            "Icons/ItemsGenerated/Metal_Copper_Decorative.png",
            "Icons/ItemsGenerated/Metal_Copper_Gutter_Vertical.png",
            "Icons/ItemsGenerated/Metal_Zinc_Pipe_Large_Mouthpiece.png",
            "Icons/ItemsGenerated/Metal_Copper_Pipe_Chimney.png",
            "Icons/ItemsGenerated/Rubble_Aqua.png",
            "Icons/ItemsGenerated/Rubble_Basalt.png",
            "Icons/ItemsGenerated/Rubble_Calcite.png",
            "Icons/ItemsGenerated/Rubble_Chalk.png",
            "Icons/ItemsGenerated/Rubble_Lime.png",
            "Icons/ItemsGenerated/Rubble_Marble.png",
            "Icons/ItemsGenerated/Rubble_Sandstone.png",
            "Icons/ItemsGenerated/Rubble_Sandstone_Red.png",
            "Icons/ItemsGenerated/Rubble_Sandstone_White.png",
            "Icons/ItemsGenerated/Rubble_Slate.png",
            "BlockTextures/Cloth_Blue.png",
            "BlockTextures/Furniture_Village_Crate.png",
            "BlockTextures/Glass_Test_Blue.png",
            "BlockTextures/Metal_Bronze.png",
            "BlockTextures/Metal_Bronze_Smooth.png",
            "BlockTextures/Metal_Copper.png",
            "BlockTextures/Metal_Copper_Smooth.png",
            "BlockTextures/Metal_Iron.png",
            "BlockTextures/Metal_Iron_Decorative.png",
            "BlockTextures/Metal_Iron_Smooth.png",
            "BlockTextures/Metal_Zinc.png",
            "BlockTextures/Metal_Zinc_Smooth.png",
            "BlockTextures/Rock_Basalt_Brick.png",
            "BlockTextures/Soil_Clay_Brick.png",
            "BlockTextures/Wood_Hardwood_Planks.png",
            "BlockTextures/Wood_Lightwood_Planks.png",
            "BlockTextures/Wood_Softwood_Planks_Side.png",
            "Icons/ItemsGenerated/Bench_Furnace_Simple.png",
            "Icons/ItemsGenerated/Bench_Furnace.png",
            "Icons/ItemsGenerated/Bench_Salvage.png",
            "Icons/ItemsGenerated/Bench_Stonecutter.png",
            "Icons/ItemsGenerated/Deco_Lantern.png",
            "Icons/ItemsGenerated/Deco_Lever.png",
            "Icons/ItemsGenerated/Furniture_Ancient_Crate.png",
            "Icons/ItemsGenerated/Furniture_Village_Crate.png",
            "Icons/ItemsGenerated/Glass_Test_Blue.png",
            "Icons/ItemsGenerated/Ingredient_Crystal_Fragments_Blue.png",
            "Icons/ItemsGenerated/Ingredient_Crystal_Fragments_Green.png",
            "Icons/ItemsGenerated/Ingredient_Crystal_Fragments_Purple.png",
            "Icons/ItemsGenerated/Ingredient_Crystal_Fragments_Red.png",
            "Icons/ItemsGenerated/Ingredient_Crystal_Fragments_Yellow.png",
            "Icons/ItemsGenerated/Metal_Bronze_Ornate.png",
            "Icons/ItemsGenerated/Metal_Bronze_Pipe_Large_Mouthpiece.png",
            "Icons/ItemsGenerated/Metal_Bronze_Pipe_Large.png",
            "Icons/ItemsGenerated/Metal_Bronze_Pipe_Long.png",
            "Icons/ItemsGenerated/Metal_Copper_Ornate.png",
            "Icons/ItemsGenerated/Metal_Copper_Pipe_Large_Mouthpiece.png",
            "Icons/ItemsGenerated/Metal_Copper_Pipe_Long.png",
            "Icons/ItemsGenerated/Metal_Copper_Smooth.png",
            "Icons/ItemsGenerated/Metal_Iron_Decorative.png",
            "Icons/ItemsGenerated/Metal_Iron_Gutter_WaterFilter.png",
            "Icons/ItemsGenerated/Metal_Iron_Gutter.png",
            "Icons/ItemsGenerated/Metal_Iron_Gutter_Horizontal.png",
            "Icons/ItemsGenerated/Metal_Iron_Gutter_Vertical.png",
            "Icons/ItemsGenerated/Metal_Iron_Half.png",
            "Icons/ItemsGenerated/Metal_Iron_Ornate.png",
            "Icons/ItemsGenerated/Bench_Tannery.png",
            "Icons/ItemsGenerated/Metal_Iron_Pipe_Large.png",
            "Icons/ItemsGenerated/Metal_Iron_Pipe_Long.png",
            "Icons/ItemsGenerated/Metal_Iron_Pipe_Short.png",
            "Icons/ItemsGenerated/Metal_Zinc_Decorative.png",
            "Icons/ItemsGenerated/Metal_Zinc_Pipe_Large.png",
            "Icons/ItemsGenerated/Metal_Gold_Pipe_Long.png",
            "Icons/ItemsGenerated/Metal_Copper_Pipe_Large.png",
            "Icons/ItemsGenerated/Metal_Bronze_Decorative.png",
            "Icons/ItemsGenerated/Metal_Bronze_Smooth.png",
            "BlockTextures/Metal_Goblin_Iron.png",
            "BlockTextures/Metal_Goblin_Iron_Decorative.png",
            "Blocks/Structures/Tubes/Corner_Textures/Metal_Gold.png",
            "Blocks/Structures/Tubes/Corner_Textures/Metal_Orbis_Copper.png",
            "Icons/ItemsGenerated/Potion_Purify.png",
            "Icons/ItemsGenerated/Tool_Hammer_Iron.png",
            "Icons/ItemsGenerated/Rock_Basalt_Brick_Ornate.png",
            "Icons/ItemsGenerated/Tool_Drill_Scrap.png",
            "Icons/ItemsGenerated/Wood_Hardwood_Ornate.png",
            "Icons/ItemsGenerated/Wood_Lightwood_Planks_Half.png",
            "Icons/ItemsGenerated/Wood_Softwood_Ornate.png",
            "Items/Consumables/Potions/Potion.blockymodel",
            "Items/Consumables/Potions/Potion_Textures/Iridescent.png",
            "Blocks/Structures/Tubes/Corner.blockymodel",
            "Blocks/Structures/Tubes/Long.blockymodel",
            "Blocks/Structures/Tubes/Prototype_Tubes/Prototype_Fullsided.blockymodel",
            "Blocks/Structures/Tubes/Corner_Textures/Metal_Bronze.png",
            "Blocks/Structures/Tubes/Corner_Textures/Metal_Copper.png",
            "Blocks/Structures/Tubes/Corner_Textures/Metal_Iron.png",
            "BlockTextures/Rock_Stone_Brick_Mossy.png",
            "Icons/ItemsGenerated/Bench_Anvil.png");

    /** Made before the rule that a model fills its block. */
    private static final Set<String> FIRST_MODELS =
            Set.of("Converter", "Engine", "Gear_Large", "Gear_Small", "Shaft", "Switch_Off", "Switch_On");

    @Test
    void everyModelTextureAndAnimationABlockNamesExists() throws IOException {
        List<String> named = new ArrayList<>();
        try (Stream<Path> files = Files.list(ITEMS)) {
            for (Path file : files.toList()) {
                collect(BsonDocument.parse(Files.readString(file)).get("BlockType"), named);
            }
        }

        assertThat(named)
                .isNotEmpty()
                .allSatisfy(path -> assertThat(HYTALE.contains(path) || Files.isRegularFile(COMMON.resolve(path)))
                        .as(path)
                        .isTrue());
    }

    @Test
    void noTwoBlocksOfOursLookTheSame() throws IOException {
        var looks = new TreeMap<String, String>();
        try (Stream<Path> files = Files.list(ITEMS)) {
            for (Path file : files.toList()) {
                var type = BsonDocument.parse(Files.readString(file)).get("BlockType");
                if (type != null) {
                    var block = type.asDocument();
                    looks.put(
                            file.getFileName().toString(),
                            block.get("CustomModel") + " " + block.get("CustomModelTexture") + " "
                                    + block.get("Textures"));
                }
            }
        }

        assertThat(looks.values()).isNotEmpty().doesNotHaveDuplicates();
    }

    @Test
    void everyItemOfOursHasAnIconOfItsOwnThatExists() throws IOException {
        var icons = new TreeMap<String, String>();
        try (Stream<Path> files = Files.list(ITEMS)) {
            for (Path file : files.toList()) {
                var item = BsonDocument.parse(Files.readString(file));
                // None is inherited: a parent's icon is the parent's look.
                icons.put(
                        file.getFileName().toString(),
                        item.getString("Icon", new BsonString("")).getValue());
            }
        }

        icons.forEach((item, icon) -> assertThat(HYTALE.contains(icon) || Files.isRegularFile(COMMON.resolve(icon)))
                .as(item + " " + icon)
                .isTrue());
        assertThat(icons.values()).isNotEmpty().doesNotHaveDuplicates();
    }

    private static void collect(BsonValue value, List<String> named) {
        if (value == null) {
            return;
        }
        if (value.isDocument()) {
            value.asDocument().values().forEach(child -> collect(child, named));
        } else if (value.isArray()) {
            value.asArray().forEach(child -> collect(child, named));
        } else if (value.isString()) {
            String text = value.asString().getValue();
            if (text.endsWith(".png") && !text.startsWith("Icons/")
                    || text.endsWith(".blockymodel")
                    || text.endsWith(".blockyanim")) {
                named.add(text);
            }
        }
    }

    /** x0, x1, y0, y1, z0, z1 in 32nds of a block, from its west, bottom and north edge's middle. */
    private record Box(double[] at) {
        boolean overlaps(Box other, int axis) {
            return at[axis * 2] < other.at[axis * 2 + 1] && other.at[axis * 2] < at[axis * 2 + 1];
        }

        /** Two faces in one plane, looking the same way, flicker in a game. */
        boolean fights(Box other) {
            for (int face = 0; face < 6; face++) {
                int axis = face / 2;
                if (at[face] == other.at[face] && overlaps(other, (axis + 1) % 3) && overlaps(other, (axis + 2) % 3)) {
                    return true;
                }
            }
            return false;
        }
    }

    @Test
    void ourModelsParseAndTheNewOnesFillTheirBlockWithoutLeavingIt() throws IOException {
        var models = new TreeMap<String, BsonDocument>();
        try (Stream<Path> files = Files.walk(COMMON)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".blockymodel"))
                    .toList()) {
                models.put(
                        file.getFileName().toString().replace(".blockymodel", ""),
                        BsonDocument.parse(Files.readString(file)));
            }
        }

        assertThat(models.keySet()).containsAll(FIRST_MODELS);
        models.forEach((name, model) -> {
            List<String> ids = new ArrayList<>();
            List<Box> still = new ArrayList<>();
            List<Box> all = new ArrayList<>();
            boxes(model.getArray("nodes"), new double[3], false, ids, still, all);
            assertThat(ids).as(name).doesNotHaveDuplicates();
            if (FIRST_MODELS.contains(name)) {
                return;
            }
            // Cables and pipes join at the faces, so the model has to reach each of them.
            double[] edge = {-16, 16, 0, 32, -16, 16};
            for (int face = 0; face < 6; face++) {
                int side = face;
                var reach = all.stream().mapToDouble(box -> box.at()[side]);
                assertThat(
                                side % 2 == 0
                                        ? reach.min().orElseThrow()
                                        : reach.max().orElseThrow())
                        .as(name + " face " + face)
                        .isEqualTo(edge[face]);
            }
            for (int i = 0; i < still.size(); i++) {
                for (int j = i + 1; j < still.size(); j++) {
                    assertThat(still.get(i).fights(still.get(j)))
                            .as(name + " boxes " + i + " and " + j)
                            .isFalse();
                }
            }
        });
    }

    private static void boxes(
            Iterable<BsonValue> nodes,
            double[] parent,
            boolean turning,
            List<String> ids,
            List<Box> still,
            List<Box> all) {
        for (BsonValue value : nodes) {
            BsonDocument node = value.asDocument();
            ids.add(node.getString("id").getValue());
            double[] at = new double[3];
            for (int axis = 0; axis < 3; axis++) {
                at[axis] = parent[axis]
                        + node.getDocument("position")
                                .getNumber("xyz".substring(axis, axis + 1))
                                .doubleValue();
            }
            boolean turns = turning || node.getString("name").getValue().equals("Turning");
            BsonDocument shape = node.getDocument("shape");
            if (shape.getString("type").getValue().equals("box")) {
                double[] box = new double[6];
                for (int axis = 0; axis < 3; axis++) {
                    double half = shape.getDocument("settings")
                                    .getDocument("size")
                                    .getNumber("xyz".substring(axis, axis + 1))
                                    .doubleValue()
                            / 2;
                    box[axis * 2] = at[axis] - half;
                    box[axis * 2 + 1] = at[axis] + half;
                }
                all.add(new Box(box));
                if (!turns) {
                    still.add(new Box(box));
                }
            }
            if (node.containsKey("children")) {
                boxes(node.getArray("children"), at, turns, ids, still, all);
            }
        }
    }
}
