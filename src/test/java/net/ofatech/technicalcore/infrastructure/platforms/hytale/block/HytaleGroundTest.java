package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.structure.Site;
import org.junit.jupiter.api.Test;

class HytaleGroundTest {

    @Test
    void aClaimQuestionThatFailsIsLoggedOnceUntilOneWorksAgain() {
        List<Object> warnings = new ArrayList<>();
        Log log = (Log) Proxy.newProxyInstance(
                Log.class.getClassLoader(), new Class<?>[] {Log.class}, (proxy, method, args) -> {
                    assertThat(method.getName()).isEqualTo("warn");
                    return warnings.add(args[0]);
                });
        HytaleGround ground = new HytaleGround(null, () -> 0, log, new AtomicBoolean());
        BlockPos at = new BlockPos(1, 2, 3);

        for (int i = 0; i < 3; i++) {
            assertThat(ground.ask(at, () -> {
                        throw new IllegalStateException("gone");
                    }))
                    .isEqualTo(Site.Land.UNKNOWN);
        }
        assertThat(warnings).hasSize(1);

        assertThat(ground.ask(at, () -> Site.Land.ALLOWED)).isEqualTo(Site.Land.ALLOWED);
        ground.ask(at, () -> {
            throw new LinkageError("gone");
        });
        assertThat(warnings).hasSize(2);
    }

    @Test
    void readersThatShareAFlagLogOnceTogether() {
        List<Object> warnings = new ArrayList<>();
        Log log = (Log) Proxy.newProxyInstance(
                Log.class.getClassLoader(), new Class<?>[] {Log.class}, (proxy, method, args) -> warnings.add(args[0]));
        AtomicBoolean failed = new AtomicBoolean();

        for (int i = 0; i < 2; i++) {
            new HytaleGround(null, () -> 0, log, failed).ask(new BlockPos(1, 2, 3), () -> {
                throw new IllegalStateException("gone");
            });
        }
        assertThat(warnings).hasSize(1);
    }
}
