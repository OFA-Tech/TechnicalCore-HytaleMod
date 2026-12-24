package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import net.ofatech.technicalcore.domain.line.BlockPos;
import org.junit.jupiter.api.Test;

class BlockContainerTest {

    @Test
    void everyCellOfALargeBlockLeadsToItsMainBlock() {
        BlockPos main = new BlockPos(-3, 64, 31);

        assertThat(BlockContainer.mainBlock(main, FillerBlockUtil.NO_FILLER)).isEqualTo(main);
        assertThat(BlockContainer.mainBlock(new BlockPos(-2, 65, 30), FillerBlockUtil.pack(1, 1, -1)))
                .isEqualTo(main);
    }
}
