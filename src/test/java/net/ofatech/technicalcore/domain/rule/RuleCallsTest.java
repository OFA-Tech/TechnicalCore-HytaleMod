package net.ofatech.technicalcore.domain.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import net.ofatech.technicalcore.domain.guard.DomainException;
import org.junit.jupiter.api.Test;

class RuleCallsTest {

    private static final long MILLI = 1_000_000;

    private long now;
    private final RuleCalls calls = new RuleCalls(() -> now);

    @Test
    void fiveSlowCallsInARowAreRefused() {
        for (int i = 0; i < 4; i++) {
            assertThat(call(11)).isEqualTo("answer");
        }
        assertThatThrownBy(() -> call(11)).isInstanceOf(DomainException.class).hasMessageContaining("slow");
        for (int i = 0; i < 4; i++) {
            assertThat(call(11)).as("a new try starts from zero").isEqualTo("answer");
        }
        assertThatThrownBy(() -> call(11)).as("and ends the same way").isInstanceOf(DomainException.class);
    }

    @Test
    void oneFastCallForgivesTheSlowOnes() {
        for (int i = 0; i < 20; i++) {
            call(i % 5 == 4 ? 10 : 500);
        }
    }

    @Test
    void noAnswerIsAnError() {
        assertThatThrownBy(() -> calls.ask(() -> null)).isInstanceOf(DomainException.class);
    }

    @Test
    void anErrorOfTheAddonIsAnOrdinaryFailure() {
        for (Error error : List.of(new StackOverflowError(), new AssertionError("no"), new NoSuchMethodError("old"))) {
            assertThatThrownBy(() -> calls.ask(() -> {
                        throw error;
                    }))
                    .isInstanceOf(RuntimeException.class)
                    .hasCause(error);
        }
    }

    @Test
    void anErrorOfTheMachineIsNotTaken() {
        Error error = new OutOfMemoryError("full");
        assertThatThrownBy(() -> calls.ask(() -> {
                    throw error;
                }))
                .isSameAs(error);
    }

    private String call(long millis) {
        return calls.ask(() -> {
            now += millis * MILLI;
            return "answer";
        });
    }
}
