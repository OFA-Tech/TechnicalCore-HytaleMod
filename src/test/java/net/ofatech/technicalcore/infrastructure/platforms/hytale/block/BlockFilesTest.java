package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.codec.ExtraInfo;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.ofatech.technicalcore.api.AddonList;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.machine.OwnBlocks;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeSettings;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.bson.BsonDocument;
import org.junit.jupiter.api.Test;

/** The asset files name our types, items and texts as plain text, so only a test can tie them to the code. */
class BlockFilesTest {

    private static final Path SERVER = Path.of("src/main/resources/Server");
    private static final List<String> LANGUAGES = List.of("en-US", "pt-BR", "es-ES");

    private final AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());
    private final Map<String, BsonDocument> items = items();

    BlockFilesTest() throws IOException {
        new OwnBlocks(lists, new FakeSettings().api).setup(null);
    }

    @Test
    void shipsTheFiveBlocksAndTheUpgrade() {
        assertThat(items.keySet())
                .containsExactly(
                        "TechnicalCore_Battery",
                        "TechnicalCore_Cable",
                        "TechnicalCore_Electric_Furnace",
                        "TechnicalCore_Generator",
                        "TechnicalCore_Storage_Crate",
                        "TechnicalCore_Upgrade_Speed");
    }

    @Test
    void everyBlockOfOursNamesATypeWeRegister() {
        Map<BlockKind, AddonList<?>> byKind = Map.of(
                BlockKind.MACHINE, lists.machines(),
                BlockKind.GENERATOR, lists.generators(),
                BlockKind.BATTERY, lists.batteries(),
                BlockKind.CABLE, lists.cables());
        Map<String, OwnBlock> own = own();

        assertThat(own).hasSize(4);
        own.forEach((id, block) ->
                assertThat(byKind.get(block.kind()).find(block.type())).as(id).isPresent());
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
            if (block.kind() == BlockKind.CABLE) {
                assertThat(interactions).as(id).isEmpty();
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
                    .isEqualTo(MachinePage.ID);
        });
    }

    @Test
    void containersHaveRoomForTheirInputs() {
        assertThat(capacity("TechnicalCore_Generator"))
                .isEqualTo(own().get("TechnicalCore_Generator").inputs());
        assertThat(capacity("TechnicalCore_Electric_Furnace"))
                .isGreaterThan(own().get("TechnicalCore_Electric_Furnace").inputs());
        assertThat(capacity("TechnicalCore_Storage_Crate")).isEqualTo(40);
    }

    @Test
    void everyShapeStateExists() {
        own().keySet().forEach(id -> {
            BsonDocument type = blockType(id);
            BsonDocument states =
                    type.getDocument("State", new BsonDocument()).getDocument("Definitions", new BsonDocument());
            type.getDocument("ConnectedBlockRuleSet")
                    .getDocument("TemplatedShapes")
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
    void theUpgradeItemIsTheOneTheCodeExpects() {
        assertThat(items)
                .containsKey(lists.upgrades()
                        .find("technicalcore:speed")
                        .orElseThrow()
                        .item());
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
