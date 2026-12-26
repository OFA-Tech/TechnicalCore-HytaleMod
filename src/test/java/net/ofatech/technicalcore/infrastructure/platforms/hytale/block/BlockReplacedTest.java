package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hypixel.hytale.server.core.modules.block.BlockReplaceEvent;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** The handler is given no world here, so it can only stay silent by stopping before it looks at one. */
class BlockReplacedTest {

    private final RecordingLog log = new RecordingLog();
    private final BlockSystems.Replaced replaced = new BlockSystems.Replaced(null, null, log);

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

    /** A later Hytale that renamed the private fields: the mod still starts, and behaves as before. */
    @Test
    void anEventWithoutThoseFieldsIsLoggedOnceAndEveryCoveredBlockHandsOver() {
        var renamed = new BlockSystems.Replaced(null, null, log, BlockReplacedTest.class);
        var event = newBlockStartingAt(10, 64, -3);
        event.next(10, 65, -3);
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> renamed.handle(0, null, null, null, event))
                    .isInstanceOf(NullPointerException.class);
        }
        assertThat(log.lines).singleElement().asString().startsWith("WARN").contains("baseX");
    }
}
