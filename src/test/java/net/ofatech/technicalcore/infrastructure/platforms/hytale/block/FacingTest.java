package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.VariantRotation;
import java.util.stream.Stream;
import net.ofatech.technicalcore.domain.line.Face;
import org.junit.jupiter.api.Test;

class FacingTest {

    @Test
    void anUnturnedBlockFacesUp() {
        assertThat(BlockSystems.facing(RotationTuple.NONE)).isEqualTo(Face.UP);
    }

    @Test
    void theSixDirectionsOfABlockAreSixFaces() {
        assertThat(Stream.concat(Stream.of(RotationTuple.NONE), Stream.of(VariantRotation.DoublePipe.getRotations()))
                        .map(BlockSystems::facing))
                .containsExactlyInAnyOrder(Face.values());
    }
}
