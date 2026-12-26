package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hypixel.hytale.server.core.modules.block.BlockReplaceEvent;
import org.junit.jupiter.api.Test;

/** The handler is given no world here, so it can only stay silent by stopping before it looks at one. */
class BlockReplacedTest {

    private final BlockSystems.Replaced replaced = new BlockSystems.Replaced(null, null);

    private static BlockReplaceEvent newBlockStartingAt(int x, int y, int z) {
        return new BlockReplaceEvent(null, x, y, z, null, x, y, z);
    }

    @Test
    void aBlockCoveredByASideCellOfTheNewOneHandsNothingOver() {
        var event = newBlockStartingAt(10, 64, -3);
        event.next(10, 65, -3);
        assertThatCode(() -> replaced.handle(0, null, null, null, event)).doesNotThrowAnyException();
    }

    @Test
    void theBlockWhereTheNewOneStartsIsStillHandedOver() {
        var event = newBlockStartingAt(10, 64, -3);
        assertThatThrownBy(() -> replaced.handle(0, null, null, null, event)).isInstanceOf(NullPointerException.class);
    }
}
