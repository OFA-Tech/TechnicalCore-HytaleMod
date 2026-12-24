package net.ofatech.technicalcore.domain.energy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import net.ofatech.technicalcore.domain.guard.DomainException;
import org.junit.jupiter.api.Test;

class StepTest {

    @Test
    void smallPowersAddUpOverManyShortSteps() {
        Step step = Step.first(33);
        long joules = 0;
        for (int i = 0; i < 1_000; i++) {
            joules += step.joules(10);
            step = step.next(33);
        }

        assertThat(joules).isEqualTo(330);
    }

    @Test
    void aSecondIsExactlyThePowerHoweverItIsCut() {
        Step first = Step.first(999);
        Step second = first.next(1);

        assertThat(first.joules(7) + second.joules(7)).isEqualTo(7);
    }

    @Test
    void theLargestPowerDoesNotOverflow() {
        assertThat(Step.first(1_000).next(60_000).joules(Cable.MAX)).isEqualTo(60 * Cable.MAX);
    }

    @Test
    void aStepWithoutTimeIsRefused() {
        assertThatThrownBy(() -> Step.first(0)).isInstanceOf(DomainException.class);
    }
}
