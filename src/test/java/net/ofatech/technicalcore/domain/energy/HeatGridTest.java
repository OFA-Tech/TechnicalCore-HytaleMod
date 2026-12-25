package net.ofatech.technicalcore.domain.energy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import org.junit.jupiter.api.Test;

class HeatGridTest {

    private static final Set<Face> ALL = EnumSet.allOf(Face.class);
    private static final int PER_DEGREE = 200;

    private final PowerGrid grid = PowerGrid.heat();

    /** Gives or takes any amount at its temperature. */
    private static final class Fake implements Device {
        private final int celsius;
        private final long wants;
        private final long has;
        private long got;
        private long gave;

        private Fake(int celsius, long wants, long has) {
            this.celsius = celsius;
            this.wants = wants;
            this.has = has;
        }

        @Override
        public int celsius() {
            return celsius;
        }

        @Override
        public long demand() {
            return wants;
        }

        @Override
        public void receive(long joules) {
            got += joules;
        }

        @Override
        public long offer() {
            return has;
        }

        @Override
        public void take(long joules) {
            gave += joules;
        }
    }

    @Test
    void aSourceWarmsTheLineUpToItsTemperatureAndNoFurther() {
        pipe(1, 0, 0);
        Fake fire = attach(0, new Fake(600, 0, 1_000));

        steps(2_000);

        assertThat(celsius(1)).isEqualTo(600);
        assertThat(fire.gave).isEqualTo(580 * PER_DEGREE);
    }

    @Test
    void aUserGetsNothingUntilTheLineIsWarmEnough() {
        pipe(1, 99 * PER_DEGREE, 0);
        Fake boiler = attach(2, new Fake(120, 500, 0));
        steps(20);
        assertThat(boiler.got).isZero();

        Fake fire = attach(0, new Fake(600, 0, 500));
        steps(20);

        assertThat(boiler.got).isPositive();
        assertThat(fire.gave).isEqualTo(boiler.got + grid.lines().total() - 99 * PER_DEGREE);
        assertThat(celsius(1)).isGreaterThanOrEqualTo(120);
    }

    @Test
    void everyPipeLosesHeatAlsoWhenOneStepIsTooShortForAJoule() {
        pipe(1, 100 * PER_DEGREE, 100);
        pipe(2, 100 * PER_DEGREE, 100);

        steps(20);

        // 100 degrees above the air x 0.1 W x 2 pipes, and a little less while it cools.
        assertThat(200 * PER_DEGREE - grid.lines().total()).isBetween(19L, 20L);
    }

    @Test
    void aLineWithoutASourceCoolsToTheAirAndStaysThere() {
        pipe(1, 5 * PER_DEGREE, 100_000);

        steps(2_000);
        assertThat(celsius(1)).isEqualTo(20);
        assertThat(grid.lines().total()).isZero();

        steps(100);
        assertThat(grid.lines().total()).isZero();
    }

    @Test
    void aHotAndAColdLineMeetInTheMiddle() {
        pipe(1, 100 * PER_DEGREE, 0);
        pipe(3, 0, 0);
        steps(1);
        assertThat(celsius(1)).isEqualTo(120);
        assertThat(celsius(3)).isEqualTo(20);

        pipe(2, 0, 0);
        steps(1);

        assertThat(celsius(1)).isEqualTo(53);
        assertThat(grid.lines().total()).isEqualTo(100 * PER_DEGREE);
    }

    @Test
    void aLineThatGrewLosesWhatItsPipesLoseNowAndNoMore() {
        pipe(1, 1_000 * PER_DEGREE, 1_000);
        steps(20);

        pipe(2, 0, 1_000);
        long before = grid.lines().total();
        steps(20);

        // About 500 degrees above the air x 1 W x 2 pipes for one second.
        assertThat(before - grid.lines().total()).isBetween(990L, 1_000L);
    }

    @Test
    void aLineThatWasCutLosesOnlyWhatItsPipesStillLose() {
        pipe(1, 500 * PER_DEGREE, 1_000);
        pipe(2, 500 * PER_DEGREE, 1_000);
        steps(20);

        grid.lines().breakCable(at(2));
        steps(1);
        long before = grid.lines().total();
        steps(20);

        // About 500 degrees above the air x 1 W x 1 pipe for one second.
        assertThat(before - grid.lines().total()).isBetween(490L, 500L);
    }

    @Test
    void aBrokenPipeTakesItsHeatIntoTheAir() {
        pipe(1, 500 * PER_DEGREE, 0);
        pipe(2, 500 * PER_DEGREE, 0);
        steps(1);

        assertThat(grid.lines().breakCable(at(2))).isEqualTo(500 * PER_DEGREE);
        assertThat(celsius(1)).isEqualTo(520);
    }

    @Test
    void joinedPipesEvenOutAtOnceAlsoIfOneIsTakenAwayBeforeAnythingFlows() {
        pipe(1, 100 * PER_DEGREE, 0);
        pipe(3, 0, 0);
        grid.lines().update();
        pipe(2, 0, 0);
        grid.lines().update();

        grid.lines().breakCable(at(3));
        grid.lines().update();

        assertThat(celsius(1)).isEqualTo(53);
    }

    private long celsius(int x) {
        LineStatus status = grid.lines().status(grid.lines().lineAt(at(x)));
        return HeatLoad.celsius(status.stored(), status.capacity());
    }

    @Test
    void aLineCoolsToTheAirWhileOtherLinesKeepChanging() {
        pipe(1, 5 * PER_DEGREE, 100);
        steps(1);

        for (int second = 0; second < 10_000; second++) {
            pipe(10, 0, 0);
            steps(10);
            grid.lines().unload(at(10));
            steps(10);
        }

        assertThat(celsius(1)).isEqualTo(20);
    }

    @Test
    void joinedLinesOweTheAirWhatBothOwed() {
        pipe(1, 0, 100);
        pipe(3, 0, 100);
        steps(1);
        EnergyLines lines = grid.lines();
        lines.lossRest(lines.lineAt(at(1)), 600_000);
        lines.lossRest(lines.lineAt(at(3)), 700_000);

        pipe(2, 0, 100);
        lines.update();

        assertThat(lines.lossRest(lines.lineAt(at(1)))).isEqualTo(1_300_000);
    }

    @Test
    void aCutLineOwesTheAirWhatItOwedOnceOnly() {
        for (int x = 1; x <= 3; x++) {
            pipe(x, 0, 100);
        }
        steps(1);
        EnergyLines lines = grid.lines();
        lines.lossRest(lines.lineAt(at(1)), 700_000);

        lines.breakCable(at(2));
        lines.update();

        assertThat(lines.lossRest(lines.lineAt(at(1))) + lines.lossRest(lines.lineAt(at(3))))
                .isEqualTo(700_000);
    }

    @Test
    void aLineThatIsAsColdAsTheAirStillOwesWhatItOwed() {
        pipe(1, 0, 100);
        steps(1);
        EnergyLines lines = grid.lines();
        lines.lossRest(lines.lineAt(at(1)), 700_000);

        steps(20);

        assertThat(lines.total()).isZero();
        assertThat(lines.lossRest(lines.lineAt(at(1)))).isEqualTo(700_000);
    }

    private void pipe(int x, long share, long milliwattsLost) {
        grid.lines().add(at(x), new Cable(PER_DEGREE, 10_000, milliwattsLost), ALL, share);
    }

    private Fake attach(int x, Fake device) {
        grid.attach(at(x), device, ALL);
        return device;
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    private void steps(int count) {
        for (int i = 0; i < count; i++) {
            grid.step(50);
        }
    }
}
