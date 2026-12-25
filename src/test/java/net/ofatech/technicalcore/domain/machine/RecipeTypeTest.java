package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import org.junit.jupiter.api.Test;

class RecipeTypeTest {

    private static final ContentAmount WATER = new ContentAmount("test:liquids", "test:water", 40);

    private static RecipeType recipe(List<ContentAmount> used, List<ContentAmount> made) {
        return new RecipeType("Furnace", 500, List.of(), List.of(), used, made);
    }

    @Test
    void aContentNamedTwiceIsNamedOnceWithTheSum() {
        var gas = new ContentAmount("test:gases", "test:water", 5);

        RecipeType recipe = recipe(List.of(WATER, gas, WATER), List.of(WATER, WATER));

        var twice = new ContentAmount("test:liquids", "test:water", 80);
        assertThat(recipe.used()).containsExactly(twice, gas);
        assertThat(recipe.made()).containsExactly(twice);
    }

    @Test
    void aSumOverWhatOneRecipeMayNameIsRefused() {
        var half = new ContentAmount("test:liquids", "test:water", ContentAmount.MOST / 2 + 1);

        assertThatThrownBy(() -> recipe(List.of(half, half), List.of(WATER))).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> recipe(List.of(WATER), List.of(half, half))).isInstanceOf(DomainException.class);
    }
}
