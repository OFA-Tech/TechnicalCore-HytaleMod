package net.ofatech.technicalcore.infrastructure.platforms.hytale.recipe;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.server.core.asset.type.item.config.CraftingRecipe;
import com.hypixel.hytale.server.core.inventory.MaterialQuantity;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.ofatech.technicalcore.domain.machine.MetalLoops;
import net.ofatech.technicalcore.domain.ports.system.Log;
import org.junit.jupiter.api.Test;

class HytaleRecipesTest {

    private static MaterialQuantity item(String id) {
        return new MaterialQuantity(id, null, null, 1, null);
    }

    private static CraftingRecipe salvage(MaterialQuantity... outputs) {
        return new CraftingRecipe(
                new MaterialQuantity[] {item("Tool_Sickle_Copper")}, outputs[0], outputs, 1, null, 4, false, 1);
    }

    @Test
    void aLoopIsWarnedOfOnceByTheRecipesName() {
        List<String> warnings = new ArrayList<>();
        Log log = new Log() {
            public void debug(String message) {}

            public void info(String message) {}

            public void warn(String message) {
                warnings.add(message);
            }

            public void error(String message, Throwable cause) {}
        };
        var recipes = new HytaleRecipes(null, log);
        var entries = List.of(new MetalLoops.Entry(
                "their_salvage",
                List.of(new MetalLoops.Part("Ingredient_Bar_Copper", 1)),
                List.of(new MetalLoops.Part("Ore_Copper", 1)),
                true));

        recipes.warn(entries, Map.of());
        recipes.warn(entries, Map.of());

        assertThat(warnings).singleElement().asString().contains("their_salvage");
    }

    @Test
    void theOreGoesAndTheRestStays() {
        var changed = HytaleRecipes.withoutOre(salvage(item("Ore_Copper"), item("Ingredient_Fibre")))
                .orElseThrow();

        assertThat(changed.getOutputs()).extracting(MaterialQuantity::getItemId).containsExactly("Ingredient_Fibre");
        assertThat(changed.getPrimaryOutput().getItemId()).isEqualTo("Ingredient_Fibre");
        assertThat(changed.getInput()).extracting(MaterialQuantity::getItemId).containsExactly("Tool_Sickle_Copper");
        assertThat(changed.getTimeSeconds()).isEqualTo(4);
    }

    @Test
    void aRecipeWithoutThatOreIsLeftAlone() {
        assertThat(HytaleRecipes.withoutOre(salvage(item("Ingredient_Fibre")))).isEmpty();
    }
}
