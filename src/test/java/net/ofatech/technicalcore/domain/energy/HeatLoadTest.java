package net.ofatech.technicalcore.domain.energy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.ofatech.technicalcore.domain.energy.HeatLoad.Side;
import net.ofatech.technicalcore.domain.guard.DomainException;
import org.junit.jupiter.api.Test;

/** A line that needs 100 J per degree, so 1,000 J make it 30 °C. */
class HeatLoadTest {

    private static final long PER_DEGREE = 100;
    private static final long NO_LIMIT = 1_000_000;

    @Test
    void aSourceHeatsTheLineOnlyUpToItsOwnTemperature() {
        LineFlow flow = plan(List.of(), List.of(new Side(5_000, 50)), 1_000, 0);

        assertThat(flow.taken()).containsExactly(2_000L);
        assertThat(flow.stored()).isEqualTo(3_000);
        assertThat(plan(List.of(), List.of(new Side(5_000, 50)), 3_500, 0).taken())
                .containsExactly(0L);
    }

    @Test
    void aUserTakesOnlyWhatIsAboveTheTemperatureItNeeds() {
        assertThat(plan(List.of(new Side(5_000, 40)), List.of(), 3_000, 0).delivered())
                .containsExactly(1_000L);
        assertThat(plan(List.of(new Side(5_000, 40)), List.of(), 2_000, 0).delivered())
                .containsExactly(0L);
    }

    @Test
    void theColderSourceGivesFirstAndTheHotterOneTheRest() {
        LineFlow flow = plan(List.of(), List.of(new Side(5_000, 60), new Side(5_000, 40)), 0, 0);

        assertThat(flow.taken()).containsExactly(2_000L, 2_000L);
    }

    @Test
    void theUserThatNeedsTheHottestLineIsServedFirst() {
        LineFlow flow = plan(List.of(new Side(5_000, 20), new Side(5_000, 40)), List.of(), 3_000, 0);

        assertThat(flow.delivered()).containsExactly(2_000L, 1_000L);
    }

    @Test
    void equalOnesShareInProportion() {
        assertThat(plan(List.of(new Side(100, 20), new Side(300, 20)), List.of(), 200, 0)
                        .delivered())
                .containsExactly(50L, 150L);
    }

    @Test
    void theLimitCountsOnceForInAndOnceForOut() {
        LineFlow flow =
                new HeatLoad(List.of(new Side(500, 20)), List.of(new Side(500, 100))).plan(1_000, PER_DEGREE, 0, 200);

        assertThat(flow.delivered()).containsExactly(200L);
        assertThat(flow.taken()).containsExactly(200L);
        assertThat(flow.atLimit()).isTrue();
    }

    @Test
    void theAirNeverTakesMoreThanThereIs() {
        LineFlow flow = plan(List.of(), List.of(), 30, 50);

        assertThat(flow.lost()).isEqualTo(30);
        assertThat(flow.stored()).isZero();
    }

    @Test
    void randomLinesAddUpAndHeatNeverFlowsFromColdToHot() {
        for (long seed = 1; seed <= 2_000; seed++) {
            Random random = new Random(seed);
            List<Side> users = sides(random);
            List<Side> sources = sides(random);
            long stored = random.nextInt(20_000);

            LineFlow flow = new HeatLoad(users, sources)
                    .plan(stored, PER_DEGREE, random.nextInt(100), 1 + random.nextInt(10_000));

            long in = flow.taken().stream().mapToLong(Long::longValue).sum();
            long out = flow.delivered().stream().mapToLong(Long::longValue).sum();
            assertThat(flow.stored()).as("seed %s", seed).isNotNegative().isEqualTo(stored + in - out - flow.lost());
            for (int i = 0; i < users.size(); i++) {
                assertThat(flow.delivered().get(i))
                        .as("seed %s", seed)
                        .isBetween(0L, users.get(i).joules());
                if (flow.delivered().get(i) > 0) {
                    assertThat(stored).as("seed %s", seed).isGreaterThan(heat(users.get(i)));
                }
            }
            for (int i = 0; i < sources.size(); i++) {
                assertThat(flow.taken().get(i))
                        .as("seed %s", seed)
                        .isBetween(0L, sources.get(i).joules());
                if (flow.taken().get(i) > 0) {
                    assertThat(stored - out - flow.lost()).as("seed %s", seed).isLessThan(heat(sources.get(i)));
                }
            }
        }
    }

    @Test
    void aLineWithoutASourceCoolsToTheAirAndStaysThere() {
        long stored = 5_000;
        long rest = 0;
        for (int step = 0; step < 20 * 60 * 60 * 24; step++) {
            HeatLoss loss = HeatLoss.of(stored, PER_DEGREE, 100, 50, rest);
            assertThat(loss.joules()).isBetween(0L, stored);
            stored -= loss.joules();
            rest = loss.rest();
        }

        assertThat(stored).isZero();
        assertThat(HeatLoss.of(0, PER_DEGREE, 100, 50, 0)).isEqualTo(new HeatLoss(0, 0));
    }

    @Test
    void aWarmerLineLosesMore() {
        assertThat(HeatLoss.of(100_000, PER_DEGREE, 100, 1_000, 0)).isEqualTo(new HeatLoss(100, 0));
        assertThat(HeatLoss.of(200_000, PER_DEGREE, 100, 1_000, 0)).isEqualTo(new HeatLoss(200, 0));
        assertThat(HeatLoss.of(100, PER_DEGREE, 100, 1_000, 950_000)).isEqualTo(new HeatLoss(1, 50_000));
    }

    @Test
    void theTemperatureFollowsFromTheHeat() {
        assertThat(HeatLoad.celsius(0, PER_DEGREE)).isEqualTo(20);
        assertThat(HeatLoad.celsius(1_099, PER_DEGREE)).isEqualTo(30);
    }

    @Test
    void impossibleAmountsAreRefused() {
        assertThatThrownBy(() -> new Side(-1, 20)).isInstanceOf(DomainException.class);
    }

    private static LineFlow plan(List<Side> users, List<Side> sources, long stored, long loss) {
        return new HeatLoad(users, sources).plan(stored, PER_DEGREE, loss, NO_LIMIT);
    }

    private static long heat(Side side) {
        return Math.max(0, side.celsius() - 20) * PER_DEGREE;
    }

    private static List<Side> sides(Random random) {
        List<Side> sides = new ArrayList<>();
        for (int i = random.nextInt(5); i > 0; i--) {
            sides.add(new Side(random.nextInt(3_000), random.nextInt(200)));
        }
        return sides;
    }
}
