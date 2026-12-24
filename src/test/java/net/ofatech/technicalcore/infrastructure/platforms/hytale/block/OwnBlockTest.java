package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.codec.ExtraInfo;
import java.util.List;
import java.util.Map;
import net.ofatech.technicalcore.application.machine.PlacedBlocks.Kind;
import net.ofatech.technicalcore.domain.save.SavedData;
import org.bson.BsonDocument;
import org.junit.jupiter.api.Test;

class OwnBlockTest {

    private static final String ASSET = "{\"Kind\": \"Machine\", \"Type\": \"test:furnace\", \"Inputs\": 2}";

    @Test
    void readsWhatTheAssetFileSetsAndStartsWithoutSavedData() {
        OwnBlock block = decode(BsonDocument.parse(ASSET));

        assertThat(block.kind()).isEqualTo(Kind.MACHINE);
        assertThat(block.type()).isEqualTo("test:furnace");
        assertThat(block.inputs()).isEqualTo(2);
        assertThat(block.saved()).isNull();
    }

    @Test
    void keepsSavedDataOfAnyVersionThroughSavingAndLoading() {
        SavedData newer = new SavedData(99, Map.of("Energy", 5L, "Future", List.of(Map.of("Id", "x"))));
        OwnBlock block = decode(BsonDocument.parse(ASSET));
        block.save(newer);

        assertThat(decode(OwnBlock.CODEC.encode(block, new ExtraInfo())).saved())
                .isEqualTo(newer);
    }

    @Test
    void aCopyDoesNotChangeWithTheOriginal() {
        OwnBlock block = decode(BsonDocument.parse(ASSET));
        block.save(new SavedData(1, Map.of("Energy", 5L)));
        OwnBlock copy = (OwnBlock) block.clone();

        block.save(new SavedData(1, Map.of("Energy", 6L)));

        assertThat(copy.saved()).isEqualTo(new SavedData(1, Map.of("Energy", 5L)));
        assertThat(copy.type()).isEqualTo("test:furnace");
    }

    private static OwnBlock decode(BsonDocument document) {
        return OwnBlock.CODEC.decode(document, new ExtraInfo());
    }
}
