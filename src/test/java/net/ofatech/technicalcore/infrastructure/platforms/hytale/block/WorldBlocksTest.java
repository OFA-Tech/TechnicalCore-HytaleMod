package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class WorldBlocksTest {

    private final RecordingLog log = new RecordingLog();
    private final WorldBlocks world = new WorldBlocks(
            new AddonLists(new FakeClashes(), log),
            new HytaleItems(),
            new DomainEventBus(log),
            log,
            new net.ofatech.technicalcore.application.machine.ChangeLimit(System::nanoTime));

    @Test
    void aScreenThatFailsIsClosedAloneAndLoggedOnce() {
        Screen before = new Screen(1);
        Screen bad = new Screen(2);
        Screen after = new Screen(3);
        bad.failure = new IllegalStateException("bad screen");
        world.watch(before);
        world.watch(bad);
        world.watch(after);

        world.tick(1);
        world.tick(1);

        assertThat(before.refreshes).isEqualTo(2);
        assertThat(after.refreshes).isEqualTo(2);
        assertThat(bad.refreshes).isEqualTo(1);
        assertThat(bad.closes).isEqualTo(1);
        assertThat(log.lines)
                .filteredOn(line -> line.contains(bad.pos().toString()))
                .hasSize(1);
    }

    @Test
    void aScreenThatCannotEvenCloseIsStillDropped() {
        Screen bad = new Screen(1);
        Screen after = new Screen(2);
        bad.failure = new NoClassDefFoundError("gone");
        bad.closing = () -> {
            throw new IllegalStateException("cannot close");
        };
        world.watch(bad);
        world.watch(after);

        world.tick(1);
        world.tick(1);

        assertThat(bad.refreshes).isEqualTo(1);
        assertThat(after.refreshes).isEqualTo(2);
    }

    @Test
    void closingAScreenMayOpenAnotherOne() {
        Screen bad = new Screen(1);
        Screen after = new Screen(2);
        Screen opened = new Screen(3);
        bad.failure = new IllegalStateException("bad screen");
        bad.closing = () -> world.watch(opened);
        world.watch(bad);
        world.watch(after);

        world.tick(1);
        world.tick(1);

        assertThat(after.refreshes).isEqualTo(2);
        assertThat(opened.refreshes).isEqualTo(1);
    }

    @Test
    void everyTickForgetsWhatPipesKept() {
        var built = new java.util.concurrent.atomic.AtomicInteger();

        for (int tick = 0; tick < 2; tick++) {
            world.pipeRecipes()
                    .get(
                            new net.ofatech.technicalcore.application.addon.AddonLists(
                                    new net.ofatech.technicalcore.fakes.FakeClashes(),
                                    new net.ofatech.technicalcore.fakes.RecordingLog()),
                            "press",
                            100,
                            () -> {
                                built.incrementAndGet();
                                return java.util.List.of();
                            });
            world.tick(0.05f);
        }

        assertThat(built).hasValue(2);
    }

    private static final class Screen implements WorldBlocks.Viewer {
        private final int x;
        private Throwable failure;
        private Runnable closing = () -> {};
        private int refreshes;
        private int closes;

        private Screen(int x) {
            this.x = x;
        }

        @Override
        public BlockPos pos() {
            return new BlockPos(x, 0, 0);
        }

        @Override
        public boolean refresh() {
            refreshes++;
            if (failure instanceof java.lang.Error error) {
                throw error;
            }
            if (failure instanceof RuntimeException exception) {
                throw exception;
            }
            return true;
        }

        @Override
        public void close() {
            closes++;
            closing.run();
        }
    }
}
