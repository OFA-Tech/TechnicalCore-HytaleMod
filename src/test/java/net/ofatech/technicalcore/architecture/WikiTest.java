package net.ofatech.technicalcore.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.ofatech.technicalcore.api.AddonList;
import net.ofatech.technicalcore.api.TechnicalCoreApi;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.machine.OwnBlocks;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeSettings;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** Keeps the published wiki (the {@code wiki/} folder) whole and in step with the code and data files. */
class WikiTest {

    private static final Path WIKI = Path.of("wiki");
    private static final Path ITEMS = Path.of("src/main/resources/Server/Item/Items/TechnicalCore");
    private static final Path LANG = Path.of("src/main/resources/Server/Languages/en-US/technicalcore.lang");
    private static final Pattern PAGE_LINK = Pattern.compile("[]][(]([A-Za-z0-9-]+)(#[^)]*)?[)]");

    /** Hytale's items that our recipes ask for. */
    private static final Map<String, String> INGREDIENTS = Map.ofEntries(
            Map.entry("Ingredient_Bar_Copper", "Copper Bar"),
            Map.entry("Ingredient_Bar_Iron", "Iron Bar"),
            Map.entry("Potion_Empty", "Empty Potion Bottle"),
            Map.entry("Ingredient_Life_Essence", "Essence of Life"),
            Map.entry("Ingredient_Stick", "Stick"),
            Map.entry("Ingredient_Bolt_Linen", "Linen Bolt"),
            Map.entry("Tool_Pickaxe_Iron", "Iron Pickaxe"),
            Map.entry("Bench_Furnace", "Furnace"),
            Map.entry("Bench_Tannery", "Tannery"),
            Map.entry("TechnicalCore_Firebox", "Firebox"),
            Map.entry("TechnicalCore_Tank", "Tank"),
            Map.entry("Wood_Trunk", "Wood Trunk"),
            Map.entry("Rock_Stone_Cobble", "Cobblestone"),
            Map.entry("Ingredient_Bar_Bronze", "Bronze Bar"));

    private static List<Path> pages() throws IOException {
        try (Stream<Path> all = Files.list(WIKI)) {
            return all.filter(file -> file.toString().endsWith(".md")).toList();
        }
    }

    private static String page(String name) throws IOException {
        return Files.readString(WIKI.resolve(name + ".md"));
    }

    private static Set<String> found(String pattern, String text) {
        return Pattern.compile(pattern)
                .matcher(text)
                .results()
                .map(result -> result.group(1))
                .collect(java.util.stream.Collectors.toCollection(TreeSet::new));
    }

    private static List<String> rows(String name, String after) throws IOException {
        String text = page(name);
        return text.substring(text.indexOf(after))
                .lines()
                .skip(2)
                .takeWhile(line -> line.startsWith("|"))
                .toList();
    }

    @Test
    void everyLinkLeadsToAPageAndEveryPageIsInTheSidebar() throws IOException {
        Set<String> listed = found(PAGE_LINK.pattern(), page("_Sidebar"));
        for (Path file : pages()) {
            String name = file.getFileName().toString().replace(".md", "");
            for (String target : found(PAGE_LINK.pattern(), Files.readString(file))) {
                assertThat(WIKI.resolve(target + ".md"))
                        .as("%s links to %s", name, target)
                        .exists();
            }
            if (!name.startsWith("_")) {
                assertThat(listed).as("the sidebar").contains(name);
            }
        }
    }

    @Test
    void theCommandsAreThoseOfTheGame() throws IOException {
        // CommandScreensTest keeps docs/commands.md in step with the registered commands. The probe is never shipped.
        String docs = Files.readString(Path.of("docs/commands.md"));
        String shipped = docs.substring(0, docs.indexOf("## The probe"));

        assertThat(found("(?m)^\\| `(/tc[^`]*)`", page("Commands-and-Permissions")))
                .isEqualTo(found("(?m)^\\| `(/tc[^`]*)`", shipped));
    }

    @Test
    void thePermissionsAreThoseOfTheCode() throws IOException {
        JsonObject manifest = JsonParser.parseString(Files.readString(Path.of("src/main/resources/manifest.json")))
                .getAsJsonObject();
        String base = (manifest.get("Group").getAsString() + "."
                        + manifest.get("Name").getAsString())
                .toLowerCase(java.util.Locale.ROOT);
        Set<String> code = new TreeSet<>();
        try (Stream<Path> sources = Files.walk(Path.of("src/main/java"))) {
            for (Path source :
                    sources.filter(file -> file.toString().endsWith(".java")).toList()) {
                String text = Files.readString(source);
                found("getBasePermission\\(\\) \\+ \"\\.([a-z.]+)\"", text)
                        .forEach(node -> code.add(base + "." + node));
                found("\\.permission\\(\"([a-z.]+)\"\\)", text).forEach(node -> code.add(base + "." + node));
            }
        }

        assertThat(found("`(" + Pattern.quote(base) + "\\.[a-z.]+)`", page("Commands-and-Permissions")))
                .isNotEmpty()
                .isEqualTo(code);
    }

    @Test
    void theSettingsAndTheirDefaultsAreThoseOfTheCode() throws IOException {
        FakeSettings settings = new FakeSettings();
        new OwnBlocks(
                        new AddonLists(new FakeClashes(), new RecordingLog()),
                        settings.api,
                        net.ofatech.technicalcore.fakes.FakeMaterials.WATER)
                .setup(null);
        Properties texts = lang();
        List<String> rows = settings.registered.values().stream()
                .map(setting -> {
                    String key = setting.id().key();
                    String name = texts.getProperty("settings." + key.replace('-', '_'));
                    Object value = setting.defaultValue();
                    String shown = value instanceof Boolean on
                            ? (on ? "on" : "off")
                            : String.format(java.util.Locale.US, "%,d", (Integer) value);
                    String works = value instanceof Boolean ? "At once" : "After a restart";
                    return "| " + name + " | `" + key + "` | " + shown + " | " + works + " |";
                })
                .toList();

        assertThat(rows("Settings", "| Setting |")).containsExactlyElementsOf(rows);
    }

    @Test
    void theBlocksAndTheirRecipesAreThoseOfTheDataFiles() throws IOException {
        Properties texts = lang();
        List<String> rows = new ArrayList<>();
        try (Stream<Path> files = Files.list(ITEMS)) {
            for (Path file : files.sorted(Comparator.comparing(
                            (Path path) -> path.getFileName().toString()))
                    .toList()) {
                String id = file.getFileName().toString().replace(".json", "");
                JsonObject recipe = JsonParser.parseString(Files.readString(file))
                        .getAsJsonObject()
                        .getAsJsonObject("Recipe");
                if (recipe == null) {
                    continue;
                }
                List<String> inputs = new ArrayList<>();
                recipe.getAsJsonArray("Input").forEach(element -> {
                    JsonObject input = element.getAsJsonObject();
                    String item = input.has("ItemId")
                            ? input.get("ItemId").getAsString()
                            : input.get("ResourceTypeId").getAsString();
                    assertThat(INGREDIENTS).as("a name for the ingredient").containsKey(item);
                    inputs.add(input.get("Quantity").getAsInt() + " " + INGREDIENTS.get(item));
                });
                int made = recipe.has("OutputQuantity")
                        ? recipe.get("OutputQuantity").getAsInt()
                        : 1;
                rows.add("| " + texts.getProperty("items." + id + ".name") + " | " + String.join(", ", inputs) + " | "
                        + made + " |");
            }
        }

        assertThat(rows("Blocks-and-Recipes", "| Block or item |")).containsExactlyElementsOf(rows);
    }

    @Test
    void theScreenTextsAPageQuotesAreThoseOfTheGame() throws IOException {
        List<String> shown = lang().values().stream().map(String::valueOf).toList();
        for (String row : rows("Troubleshooting", "| The screen says |")) {
            String quoted = row.split("\\|")[1].strip().replace("…", "{item}");
            assertThat(shown).as("Troubleshooting").contains(quoted);
        }
        for (String quoted : found("\\*\\*([^*]+)\\*\\*", page("Screens"))) {
            if (!Set.of("use", "Ctrl+F", "Mod Hub").contains(quoted)) {
                assertThat(shown).as("Screens").contains(quoted);
            }
        }
    }

    @Test
    void theNumbersOnFeaturePagesAreThoseOfTheCode() throws IOException {
        FakeSettings settings = new FakeSettings();
        new OwnBlocks(
                        new AddonLists(new FakeClashes(), new RecordingLog()),
                        settings.api,
                        net.ofatech.technicalcore.fakes.FakeMaterials.WATER)
                .setup(null);
        java.util.function.Function<String, String> set = key -> String.format(java.util.Locale.US, "%,d", (Integer)
                settings.registered.get("technicalcore:" + key).defaultValue());
        String own =
                Files.readString(Path.of("src/main/java/net/ofatech/technicalcore/application/machine/OwnBlocks.java"));
        java.util.function.Function<String, String> constant =
                name -> found(name + " = ([0-9_]+);", own).iterator().next().replace("_", "");

        says(
                "Electric-Power",
                "Gives " + set.apply("generator-watts") + " W",
                "up to " + set.apply("solar-watts") + " W",
                "up to " + set.apply("cable-watts") + " W",
                "Stores " + set.apply("battery-joules") + " J",
                set.apply("battery-watts") + " W. Keeps",
                "Uses " + set.apply("furnace-watts") + " W",
                "Uses " + set.apply("tannery-watts") + " W for the electric tannery",
                set.apply("speed-percent") + " % faster",
                set.apply("energy-percent") + " % less energy",
                set.apply("capacity-percent") + " % more room",
                set.apply("chance-percent") + " % better chances",
                set.apply("jobs-added") + " more job at once");
        says(
                "Turning-Power",
                "Force " + set.apply("engine-force") + " J per turn, " + set.apply("engine-speed") + " turns",
                "Force " + set.apply("windmill-force") + ", " + set.apply("windmill-speed") + " turns",
                "Force " + set.apply("water-wheel-force") + ", " + set.apply("water-wheel-speed") + " turns",
                "Force " + set.apply("crank-force") + ", " + set.apply("crank-speed") + " turns",
                "for " + Integer.parseInt(constant.apply("CRANK_MILLIS")) / 1_000 + " seconds");
        says(
                "Heat-and-Steam",
                set.apply("firebox-watts") + " W of heat, up to " + constant.apply("FIREBOX_CELSIUS") + " °C",
                set.apply("lava-collector-watts") + " W of heat from lava beside it, up to "
                        + constant.apply("LAVA_CELSIUS") + " °C",
                set.apply("heater-watts") + " W, up to " + constant.apply("HEATER_CELSIUS") + " °C",
                "above " + constant.apply("BOILER_CELSIUS") + " °C");
        says(
                "Pipes-and-Tanks",
                "moves " + set.apply("pipe-items") + " items, or " + set.apply("pipe-litres") + " L",
                "holds " + set.apply("tank-litres") + " L");
        says(
                "Breaker-and-Placer",
                "| Power | " + set.apply("breaker-watts") + " W | " + set.apply("placer-watts") + " W |");
    }

    private static void says(String name, String... phrases) throws IOException {
        assertThat(page(name)).as(name).contains(phrases);
    }

    @Test
    void everyListOfTheApiIsNamedForModAuthors() throws IOException {
        Set<String> lists = Arrays.stream(TechnicalCoreApi.class.getMethods())
                .filter(method -> AddonList.class.isAssignableFrom(method.getReturnType()))
                .map(method -> method.getName())
                .collect(java.util.stream.Collectors.toCollection(TreeSet::new));

        assertThat(found("`([a-zA-Z]+)\\(\\)` \\|", page("For-Mod-Authors"))).isEqualTo(lists);
    }

    @Test
    void theHomePageSaysWhereTheModStandsAndNoPageNamesLosAlamos() throws IOException {
        assertThat(page("Home")).contains("First beta, and not yet tested in game");
        for (Path file : pages()) {
            assertThat(Files.readString(file).toLowerCase(java.util.Locale.ROOT))
                    .as(file.toString())
                    .doesNotContain("alamos");
        }
    }

    private static Properties lang() throws IOException {
        Properties texts = new Properties();
        try (var reader = Files.newBufferedReader(LANG)) {
            texts.load(reader);
        }
        return texts;
    }
}
