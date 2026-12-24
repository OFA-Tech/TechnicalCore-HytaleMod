package net.ofatech.technicalcore.domain.energy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import net.ofatech.technicalcore.domain.energy.LineLoad.Battery;
import net.ofatech.technicalcore.domain.guard.DomainException;
import org.junit.jupiter.api.Test;

class LineLoadTest {

    private static final long NO_LIMIT = 1_000_000;

    @Test
    void machinesTakeFromTheLineAndGeneratorsFillIt() {
        LineFlow flow = load(List.of(30L), List.of(50L)).plan(100, 1_000, NO_LIMIT);

        assertThat(flow.delivered()).containsExactly(30L);
        assertThat(flow.taken()).containsExactly(50L);
        assertThat(flow.stored()).isEqualTo(120);
        assertThat(flow.atLimit()).isFalse();
    }

    @Test
    void tooLittleEnergyIsSharedInProportion() {
        LineFlow flow = load(List.of(100L, 300L), List.of()).plan(200, 1_000, NO_LIMIT);

        assertThat(flow.delivered()).containsExactly(50L, 150L);
        assertThat(flow.stored()).isZero();
    }

    @Test
    void demandAboveTheLimitSlowsMachinesDownAndSaysSo() {
        LineFlow flow = load(List.of(100L, 100L), List.of()).plan(1_000, 1_000, 60);

        assertThat(flow.delivered()).containsExactly(30L, 30L);
        assertThat(flow.stored()).isEqualTo(940);
        assertThat(flow.atLimit()).isTrue();
    }

    @Test
    void aLineWithTooLittleEnergyIsNotAtItsLimit() {
        LineFlow flow = load(List.of(100L, 100L), List.of()).plan(40, 1_000, 60);

        assertThat(flow.delivered()).containsExactly(20L, 20L);
        assertThat(flow.atLimit()).isFalse();
    }

    @Test
    void deliveringEverythingAtExactlyTheLimitIsNoProblem() {
        LineFlow flow = load(List.of(60L), List.of()).plan(1_000, 1_000, 60);

        assertThat(flow.delivered()).containsExactly(60L);
        assertThat(flow.atLimit()).isFalse();
    }

    @Test
    void generatorsAreOnlyEmptiedAsFarAsThereIsRoom() {
        LineFlow flow = load(List.of(), List.of(40L, 40L)).plan(970, 1_000, NO_LIMIT);

        assertThat(flow.taken()).containsExactly(15L, 15L);
        assertThat(flow.stored()).isEqualTo(1_000);
    }

    @Test
    void anOverFullLineAcceptsNothingAndKeepsWhatItHas() {
        LineFlow flow = load(List.of(), List.of(40L)).plan(1_500, 1_000, NO_LIMIT);

        assertThat(flow.taken()).containsExactly(0L);
        assertThat(flow.stored()).isEqualTo(1_500);
    }

    @Test
    void batteriesTakeWhatTheLineCannotHold() {
        LineLoad load = new LineLoad(List.of(), List.of(100L), List.of(new Battery(0, 500, 30)));

        LineFlow flow = load.plan(950, 1_000, NO_LIMIT);

        assertThat(flow.stored()).isEqualTo(1_000);
        assertThat(flow.batteryChanges()).containsExactly(30L);
        assertThat(flow.taken()).containsExactly(80L);
    }

    @Test
    void batteriesGiveWhatIsMissingAndThenDoNotCharge() {
        LineLoad load = new LineLoad(List.of(100L), List.of(2_000L), List.of(new Battery(500, 10_000, 200)));

        LineFlow flow = load.plan(40, 1_000, NO_LIMIT);

        assertThat(flow.delivered()).containsExactly(100L);
        assertThat(flow.batteryChanges()).containsExactly(-60L);
        assertThat(flow.taken()).containsExactly(1_000L);
    }

    @Test
    void theLimitAlsoCountsWhatGoesIntoBatteries() {
        LineLoad load = new LineLoad(List.of(), List.of(500L), List.of(new Battery(0, 10_000, 10_000)));

        LineFlow flow = load.plan(950, 1_000, 200);

        assertThat(flow.taken()).containsExactly(200L);
        assertThat(flow.stored()).isEqualTo(1_000);
        assertThat(flow.batteryChanges()).containsExactly(150L);
    }

    @Test
    void negativeNumbersAreRefused() {
        assertThatThrownBy(() -> load(List.of(-1L), List.of())).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> load(List.of(), List.of(-1L))).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Battery(-1, 10, 10)).isInstanceOf(DomainException.class);
    }

    private static LineLoad load(List<Long> demands, List<Long> offers) {
        return new LineLoad(demands, offers, List.of());
    }
}
