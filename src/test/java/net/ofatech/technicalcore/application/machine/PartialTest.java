package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.Recipe;
import org.junit.jupiter.api.Test;

/** Which of the recipes that lack something a waiting machine names. */
class PartialTest {

    @Test
    void theOneWithMoreOfItsIngredientsThereIsCloser() {
        assertThat(partial(2, "b").closerThan(partial(1, "a"))).isTrue();
        assertThat(partial(1, "a").closerThan(partial(2, "b"))).isFalse();
    }

    @Test
    void withAsManyThereTheRanksOrderDecides() {
        assertThat(partial(1, "a").closerThan(partial(1, "b"))).isTrue();
        assertThat(partial(1, "b").closerThan(partial(1, "a"))).isFalse();
    }

    private static BlockHost.Partial partial(int met, String id) {
        return new BlockHost.Partial(met, new Recipe.Rank(3, 3, id), Readout.Missing.of(ItemMatch.item("test:ore")));
    }
}
