package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Reads the source: these calls need a running server, so what they answer cannot be tested here. A mod's call must not
 * get a player past a land claim.
 */
class BlockCallsClaimTest {

    @Test
    void pressAndTheBucketCallsAskTheClaim() throws IOException {
        String source = Files.readString(
                        Path.of(
                                "src/main/java/net/ofatech/technicalcore/infrastructure/platforms/hytale/block/BlockCalls.java"))
                .replaceAll("\\s", "");

        for (String call : new String[] {"press", "emptyBucket", "fillBucket"}) {
            assertThat(source)
                    .contains("returnchange(player,at,BLOCK_USE,(actions,visitor,purse)->actions." + call + "(visitor");
        }
        assertThat(source).contains("if(ifNoUse!=null&&!UseQuestion.mayUse(world.getChunkStore(),at.pos()");
    }
}
