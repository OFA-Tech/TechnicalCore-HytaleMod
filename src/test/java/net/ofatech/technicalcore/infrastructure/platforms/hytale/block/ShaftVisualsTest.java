package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.IntStream;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.rotation.Engine;
import net.ofatech.technicalcore.domain.rotation.LineSpeed;
import net.ofatech.technicalcore.domain.rotation.Motor;
import net.ofatech.technicalcore.domain.rotation.Part;
import net.ofatech.technicalcore.domain.rotation.Part.Axis;
import net.ofatech.technicalcore.domain.rotation.ShaftGrid;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class ShaftVisualsTest {

    private static final long RPM = LineSpeed.ONE_RPM;

    private final RecordingLog log = new RecordingLog();
    private final ShaftGrid grid = new ShaftGrid();
    private final Map<BlockPos, Long> shown = new LinkedHashMap<>();
    private final ShaftVisuals visuals = new ShaftVisuals(shown::put, log);
    private RuntimeException failure;
    private long now;

    @Test
    void showsTheSpeedOfEveryPartOnceUntilTheLineChanges() {
        engine(0);
        grid.add(at(1), Part.shaft(Axis.X));
        tick();
        assertThat(shown).containsOnly(Map.entry(at(0), 60 * RPM), Map.entry(at(1), 60 * RPM));

        shown.clear();
        tick();
        assertThat(shown).isEmpty();
    }

    @Test
    void aPartAddedToALineThatKeepsItsSpeedIsShownToo() {
        engine(0);
        grid.add(at(1), Part.shaft(Axis.X));
        grid.add(at(2), Part.shaft(Axis.X));
        tick();
        shown.clear();

        grid.add(at(3), Part.shaft(Axis.X));
        tick();

        assertThat(shown).containsEntry(at(3), 60 * RPM);
    }

    @Test
    void whatIsCutOffFromItsEngineStandsStill() {
        engine(0);
        grid.add(at(1), Part.shaft(Axis.X));
        grid.add(at(2), Part.shaft(Axis.X));
        tick();
        shown.clear();

        grid.remove(at(1));
        tick();

        assertThat(shown).containsEntry(at(2), 0L).doesNotContainKey(at(1));
    }

    @Test
    void aPausedLineStandsStillAndTurnsAgainWhenResumed() {
        engine(0);
        tick();
        failure = new IllegalStateException("broken engine");
        tick();
        assertThat(shown).containsEntry(at(0), 0L);

        failure = null;
        grid.lines().resume(grid.lines().lineAt(at(0)));
        tick();
        assertThat(shown).containsEntry(at(0), 60 * RPM);
    }

    @Test
    void aLongLineIsShownOverSeveralTicks() {
        engine(0);
        for (int x = 1; x <= ShaftVisuals.MAX_PER_TICK; x++) {
            grid.add(at(x), Part.shaft(Axis.X));
        }
        tick();
        assertThat(shown).hasSize(ShaftVisuals.MAX_PER_TICK);

        tick();
        assertThat(shown).hasSize(ShaftVisuals.MAX_PER_TICK + 1);
    }

    @Test
    void aPartRemovedWhileItWaitsIsNotShown() {
        engine(0);
        for (int x = 1; x <= ShaftVisuals.MAX_PER_TICK; x++) {
            grid.add(at(x), Part.shaft(Axis.X));
        }
        tick();
        BlockPos waiting = IntStream.rangeClosed(0, ShaftVisuals.MAX_PER_TICK)
                .mapToObj(ShaftVisualsTest::at)
                .filter(pos -> !shown.containsKey(pos))
                .findFirst()
                .orElseThrow();

        grid.remove(waiting);
        tick();
        tick();

        assertThat(shown).doesNotContainKey(waiting);
    }

    @Test
    void aFailureTurnsOnlyTheVisualsOffAndIsLoggedOnce() {
        ShaftVisuals broken = new ShaftVisuals(
                (pos, speed) -> {
                    throw new NoSuchMethodError("animation");
                },
                log);
        engine(0);
        grid.step(50, now);

        broken.tick(grid.lines());
        grid.add(at(1), Part.shaft(Axis.X));
        grid.step(50, now);
        broken.tick(grid.lines());

        assertThat(log.lines).hasSize(1);
    }

    @Test
    void oneTurnOfTheAnimationIsOneSecondAtNormalSpeed() {
        assertThat(ShaftVisuals.animationSpeed(60 * RPM)).isEqualTo(1f);
        assertThat(ShaftVisuals.animationSpeed(-15 * RPM / 2)).isEqualTo(0.125f);
        assertThat(ShaftVisuals.animationSpeed(0)).isZero();
        assertThat(ShaftVisuals.animationSpeed(LineSpeed.MAX_RPM * RPM)).isLessThan(100f);
    }

    @Test
    void aBlockPlacedTheOtherWayRoundPlaysTheOtherAnimation() {
        assertThat(ShaftVisuals.isBackwards(RPM, Face.EAST)).isFalse();
        assertThat(ShaftVisuals.isBackwards(RPM, Face.WEST)).isTrue();
        assertThat(ShaftVisuals.isBackwards(-RPM, Face.UP)).isTrue();
        assertThat(ShaftVisuals.isBackwards(-RPM, Face.DOWN)).isFalse();
    }

    private void tick() {
        now += 50;
        grid.step(50, now);
        visuals.tick(grid.lines());
    }

    private void engine(int x) {
        grid.add(at(x), Part.shaft(Axis.X));
        grid.addMotor(at(x), new Engine(1, 100, 60), new Motor() {
            @Override
            public long force() {
                if (failure != null) {
                    throw failure;
                }
                return 100;
            }
        });
        // The force of a new engine counts from the next step on.
        grid.step(50, now);
        grid.step(50, now);
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }
}
