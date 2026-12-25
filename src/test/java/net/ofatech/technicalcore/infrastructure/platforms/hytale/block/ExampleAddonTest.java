package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.codec.ExtraInfo;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import org.bson.BsonDocument;
import org.junit.jupiter.api.Test;

/** Addon authors copy the example, so its files must follow the same rules as ours. */
class ExampleAddonTest {

    private static final Path MAIN = Path.of("exampleaddon/src/main");
    private static final String ITEM = "TechnicalCoreExample_Mana_Press";

    private final BsonDocument item =
            BsonDocument.parse(Files.readString(MAIN.resolve("resources/Server/Item/Items/" + ITEM + ".json")));
    private final BsonDocument blockType = item.getDocument("BlockType");

    ExampleAddonTest() throws IOException {}

    @Test
    void theBlockNamesTheTypeTheCodeAdds() throws IOException {
        BsonDocument components = blockType.getDocument("BlockEntity").getDocument("Components");
        OwnBlock block = OwnBlock.CODEC.decode(components.get("TechnicalCoreBlock"), new ExtraInfo());
        String code = Files.readString(MAIN.resolve("java/net/ofatech/technicalcore/example/ExampleAddon.java"));

        assertThat(block.kind()).isEqualTo(BlockKind.MACHINE);
        assertThat(code).contains('"' + block.type() + '"');
        assertThat(components
                        .getDocument("ItemContainerBlock")
                        .getInt32("Capacity")
                        .getValue())
                .isGreaterThan(block.inputs());
    }

    @Test
    void everyBlockOfItNamesATypeTheCodeAdds() throws IOException {
        String code = Files.readString(MAIN.resolve("java/net/ofatech/technicalcore/example/ExampleAddon.java"));
        try (Stream<Path> files = Files.list(MAIN.resolve("resources/Server/Item/Items"))) {
            assertThat(files.toList()).hasSize(3).allSatisfy(file -> {
                BsonDocument type = BsonDocument.parse(Files.readString(file))
                        .getDocument("BlockType")
                        .getDocument("BlockEntity")
                        .getDocument("Components")
                        .getDocument("TechnicalCoreBlock");
                assertThat(code).contains('"' + type.getString("Type").getValue() + '"');
            });
        }
    }

    @Test
    void theBlockOpensOurPageAndDropsNothingItself() {
        BsonDocument use = blockType
                .getDocument("Interactions")
                .getDocument("Use")
                .getArray("Interactions")
                .get(0)
                .asDocument();

        assertThat(use.getDocument("Page").getString("Id").getValue()).isEqualTo(MachinePage.ID);
        assertThat(blockType
                        .getDocument("Gathering")
                        .getDocument("Breaking")
                        .getString("DropList")
                        .getValue())
                .isEqualTo("Empty");
    }

    @Test
    void itsNameIsTranslated() throws IOException {
        for (String language : List.of("en-US", "pt-BR", "es-ES")) {
            String texts = Files.readString(
                    MAIN.resolve("resources/Server/Languages/" + language + "/technicalcoreexample.lang"));
            item.getDocument("TranslationProperties")
                    .values()
                    .forEach(key -> assertThat(texts)
                            .as(language)
                            .contains(key.asString().getValue().replace("technicalcoreexample.", "") + " = "));
        }
    }
}
