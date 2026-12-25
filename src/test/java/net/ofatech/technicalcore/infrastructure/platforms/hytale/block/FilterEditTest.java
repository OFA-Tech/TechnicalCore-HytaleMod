package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import net.ofatech.technicalcore.domain.pipe.Filter;
import org.junit.jupiter.api.Test;

class FilterEditTest {

    @Test
    void anItemOffersItselfThenItsTagsAndResourceTypes() {
        assertThat(FilterEdit.choices("Ore_Iron", Map.of("Type", new String[] {"Ore"}), List.of("Rock")))
                .containsExactly("Ore_Iron", "#Type=Ore", "#Rock");
    }

    @Test
    void theNextChoiceKeepsItsPlaceItsAmountAndTheSwitch() {
        Filter filter = Filter.of(List.of("Ore_Iron", "Stone"), false).withAmount("Ore_Iron", 5);
        List<String> choices = List.of("Ore_Iron", "#Type=Ore");

        Filter next = FilterEdit.next(filter, "Ore_Iron", choices);

        assertThat(next)
                .isEqualTo(Filter.of(List.of("#Type=Ore", "Stone"), false).withAmount("#Type=Ore", 5));
        assertThat(FilterEdit.next(next, "#Type=Ore", choices)).isEqualTo(filter);
        assertThat(FilterEdit.next(filter.withAllBut(true), "Ore_Iron", choices))
                .isEqualTo(next.withAllBut(true));
    }

    @Test
    void aChoiceTheFilterAlreadyHasIsSkipped() {
        Filter filter = Filter.of(List.of("Ore_Iron", "#Type=Ore"), false);

        assertThat(FilterEdit.next(filter, "Ore_Iron", List.of("Ore_Iron", "#Type=Ore", "#Rock")))
                .isEqualTo(Filter.of(List.of("#Rock", "#Type=Ore"), false));
        assertThat(FilterEdit.next(filter, "Ore_Iron", List.of("Ore_Iron", "#Type=Ore")))
                .isEqualTo(filter);
    }

    @Test
    void anAmountIsTypedAsShownAndCountedInSmallUnits() {
        assertThat(FilterEdit.amount(" 64 ", 1)).hasValue(64);
        assertThat(FilterEdit.amount("1.5", 1_000)).hasValue(1_500);
        assertThat(FilterEdit.amount("1,5", 1_000)).hasValue(1_500);
        assertThat(FilterEdit.amount("", 1)).hasValue(0);
        assertThat(FilterEdit.amount("1000000000", 1)).hasValue(Filter.MAX_AMOUNT);
        for (String wrong : new String[] {null, "-1", "1.5", "x", "1000000001", "1e999999999"}) {
            assertThat(FilterEdit.amount(wrong, 1)).as(wrong).isEmpty();
        }
    }
}
