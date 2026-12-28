package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Hytale's assets are not loaded in a test, so the rule is tested on an item and a block type made here. */
class PlaceableItemTest {

    private static final String BUCKET = "*Container_Bucket_State_Filled_Water";

    @Test
    void aFilledContainerIsNotPlaced() {
        Item filled = new Item(BUCKET) {
            {
                hasBlockType = true;
                blockId = BUCKET;
                blockToState = Map.of(BUCKET, "Filled_Water");
            }
        };

        assertThat(HytaleBlockChanger.blockOf(filled, id -> new BlockType(id))).isEmpty();
    }

    @Test
    void anOrdinaryBlockIsStillPlaced() {
        Item stone = new Item("Rock_Stone") {
            {
                hasBlockType = true;
                blockId = "Rock_Stone";
            }
        };

        assertThat(HytaleBlockChanger.blockOf(stone, id -> new BlockType(id))).contains("Rock_Stone");
    }
}
