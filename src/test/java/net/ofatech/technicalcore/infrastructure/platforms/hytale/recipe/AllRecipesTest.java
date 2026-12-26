package net.ofatech.technicalcore.infrastructure.platforms.hytale.recipe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import net.ofatech.technicalcore.domain.machine.MetalLoops;
import net.ofatech.technicalcore.domain.machine.MetalLoops.Entry;
import net.ofatech.technicalcore.domain.machine.MetalLoops.Part;
import org.junit.jupiter.api.Test;

/** Every recipe of Hytale's own files and of ours, with the crusher's doubling. Skipped where Hytale is not installed. */
class AllRecipesTest {

    private static final Path ASSETS =
            Path.of(String.valueOf(System.getenv("APPDATA")), "Hytale/install/release/package/game/latest/Assets.zip");

    private final Map<String, JsonObject> items = new HashMap<>();
    private final Map<String, JsonObject> recipes = new HashMap<>();

    @Test
    void noRecipeMakesMetalFromNothing() throws IOException {
        assumeTrue(Files.exists(ASSETS), "Hytale is not installed here");
        read();
        List<Entry> entries = entries();

        assertThat(MetalLoops.find(entries, resources())).containsExactly(MetalLoops.SICKLE);

        entries.replaceAll(entry -> entry.id().equals(MetalLoops.SICKLE)
                ? new Entry(
                        entry.id(),
                        entry.in(),
                        entry.out().stream()
                                .filter(part -> !part.item().equals(MetalLoops.SICKLE_ORE))
                                .toList(),
                        entry.salvage())
                : entry);
        assertThat(MetalLoops.find(entries, resources())).isEmpty();
    }

    private void read() throws IOException {
        try (ZipFile zip = new ZipFile(ASSETS.toFile())) {
            for (var file : zip.stream().toList()) {
                String name = file.getName();
                if (!name.endsWith(".json") || !name.startsWith("Server/Item/")) {
                    continue;
                }
                var into = name.startsWith("Server/Item/Items/")
                        ? items
                        : name.startsWith("Server/Item/Recipes/") ? recipes : null;
                if (into != null) {
                    var parsed = JsonParser.parseString(
                            new String(zip.getInputStream(file).readAllBytes(), StandardCharsets.UTF_8));
                    // Hytale ships a few empty files.
                    if (parsed.isJsonObject()) {
                        into.put(id(name), parsed.getAsJsonObject());
                    }
                }
            }
        }
        for (var folder : List.of("Items", "Recipes")) {
            try (Stream<Path> files = Files.walk(Path.of("src/main/resources/Server/Item", folder))) {
                for (Path file : files.filter(Files::isRegularFile).toList()) {
                    (folder.equals("Items") ? items : recipes)
                            .put(id(file.getFileName().toString()), json(Files.readString(file)));
                }
            }
        }
        // The crusher's recipes are added in code; OwnBlocksTest holds that they are these.
        for (String metal : items.keySet().stream()
                .filter(item -> item.startsWith("TechnicalCore_Crushed_"))
                .map(item -> item.split("_")[2])
                .toList()) {
            recipes.put(
                    "crush_" + metal,
                    json("{\"Input\":[{\"ItemId\":\"Ore_" + metal + "\",\"Quantity\":1}],\"Output\":[{\"ItemId\":"
                            + "\"TechnicalCore_Crushed_" + metal + "_Ore\",\"Quantity\":2}]}"));
        }
    }

    private static String id(String name) {
        return name.substring(name.lastIndexOf('/') + 1, name.length() - ".json".length());
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    /** A value of an item, taken from its parents when it has none of its own. */
    private JsonObject owner(String item, String key) {
        JsonObject json = items.get(item);
        while (json != null && !json.has(key)) {
            json = json.has("Parent") ? items.get(json.get("Parent").getAsString()) : null;
        }
        return json;
    }

    private List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        recipes.forEach((id, recipe) -> entries.add(entry(id, recipe, null)));
        for (String item : items.keySet()) {
            JsonObject json = owner(item, "Recipe");
            if (json != null && json.get("Recipe").isJsonObject()) {
                entries.add(entry(item + "_Recipe", json.getAsJsonObject("Recipe"), item));
            }
        }
        return entries;
    }

    private static Entry entry(String id, JsonObject recipe, String made) {
        List<Part> out = parts(recipe.getAsJsonArray("Output"));
        if (out.isEmpty() && made != null) {
            out = List.of(new Part(
                    made,
                    recipe.has("OutputQuantity") ? recipe.get("OutputQuantity").getAsInt() : 1));
        }
        boolean salvage = recipe.has("BenchRequirement")
                && recipe.get("BenchRequirement").toString().contains("Salvagebench");
        return new Entry(id, parts(recipe.getAsJsonArray("Input")), out, salvage);
    }

    private static List<Part> parts(JsonArray materials) {
        List<Part> parts = new ArrayList<>();
        if (materials == null) {
            return parts;
        }
        for (var element : materials) {
            JsonObject material = element.getAsJsonObject();
            String item = material.has("ItemId")
                    ? material.get("ItemId").getAsString()
                    : material.has("ResourceTypeId")
                            ? "#" + material.get("ResourceTypeId").getAsString()
                            : null;
            if (item != null) {
                parts.add(new Part(
                        item,
                        material.has("Quantity") ? material.get("Quantity").getAsInt() : 1));
            }
        }
        return parts;
    }

    private Map<String, Set<String>> resources() {
        Map<String, Set<String>> resources = new HashMap<>();
        for (String item : items.keySet()) {
            JsonObject json = owner(item, "ResourceTypes");
            if (json != null && json.get("ResourceTypes").isJsonArray()) {
                for (var type : json.getAsJsonArray("ResourceTypes")) {
                    resources
                            .computeIfAbsent(type.getAsJsonObject().get("Id").getAsString(), key -> new HashSet<>())
                            .add(item);
                }
            }
        }
        return resources;
    }
}
