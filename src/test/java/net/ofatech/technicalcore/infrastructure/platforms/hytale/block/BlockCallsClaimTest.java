package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Reads the source and does not run the calls: they need a running server. A mod's call must not get a player past a
 * land claim.
 */
class BlockCallsClaimTest {

    @Test
    void everyCallForAPlayerAsksTheClaim() throws IOException {
        String source = Files.readString(
                        Path.of(
                                "src/main/java/net/ofatech/technicalcore/infrastructure/platforms/hytale/block/BlockCalls.java"))
                .replaceAll("\\s", "");

        // change() asks without a condition, and every other way into it goes through that one.
        assertThat(source).contains("if(!UseQuestion.mayUse(world.getChunkStore(),at.pos(),ref,store)){");
        assertThat(source).contains("returnchange(id,at,BLOCK_USE,change);");

        var calls = Pattern.compile("publicCompletableFuture<[^(]*?>(\\w+)\\(PlayerIdplayer,[^{]*\\{(return\\w+\\()?")
                .matcher(source);
        int found = 0;
        while (calls.find()) {
            found++;
            assertThat(calls.group(2)).as(calls.group(1)).isEqualTo("returnchange(");
        }
        // Every parameter that names the acting player belongs to one of those, or to change() itself.
        assertThat(found)
                .isEqualTo(source.split("\\(PlayerIdplayer,", -1).length - 1)
                .isGreaterThan(20);
        // A block is only acted on in own(), which is for a mod itself, and in change().
        assertThat(source.split("newMachineActions<>", -1)).hasSize(3);
    }
}
