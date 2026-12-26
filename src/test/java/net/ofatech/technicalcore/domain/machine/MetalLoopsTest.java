package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.machine.MetalLoops.Entry;
import net.ofatech.technicalcore.domain.machine.MetalLoops.Part;
import org.junit.jupiter.api.Test;

class MetalLoopsTest {

    private static final String BAR = "Ingredient_Bar_Copper";
    private static final Entry CRUSH = recipe("crush", "Ore_Copper", 1, "TechnicalCore_Crushed_Copper_Ore", 2);
    private static final Entry SMELT = recipe("smelt", "TechnicalCore_Crushed_Copper_Ore", 1, BAR, 1);
    private static final Entry SICKLE = recipe("sickle", BAR, 1, "Sickle", 1);

    private static Entry recipe(String id, String in, int taken, String out, int given) {
        return new Entry(id, List.of(new Part(in, taken)), List.of(new Part(out, given)), false);
    }

    private static Set<String> found(Entry... recipes) {
        return MetalLoops.find(List.of(recipes), Map.of("Metal_Bars", Set.of(BAR)));
    }

    @Test
    void crushingAndSmeltingMakeNoLoop() {
        assertThat(found(CRUSH, SMELT, SICKLE)).isEmpty();
    }

    @Test
    void salvageThatGivesBackAnOreForOneBarIsALoop() {
        assertThat(found(CRUSH, SMELT, SICKLE, recipe("salvage", "Sickle", 1, "Ore_Copper", 1)))
                .containsExactly("salvage");
    }

    @Test
    void salvageThatGivesBackNoMoreThanWentInIsNone() {
        Entry pick = recipe("pick", BAR, 4, "Pick", 1);

        assertThat(found(pick, recipe("salvage", "Pick", 1, "Ore_Copper", 2))).isEmpty();
    }

    @Test
    void aLoopThroughAnotherItemIsFoundHoweverTheRecipesAreOrdered() {
        Entry wire = recipe("wire", "Plate", 1, "Wire", 4);
        Entry plate = recipe("plate", BAR, 1, "Plate", 1);

        assertThat(found(recipe("melt", "Wire", 2, BAR, 1), wire, plate)).containsExactly("melt");
    }

    @Test
    void aResourceTypeCostsWhatItsCheapestItemDoes() {
        Entry block = recipe("block", "#Metal_Bars", 4, "Block", 1);

        assertThat(found(block, recipe("back", "Block", 1, BAR, 5))).containsExactly("back");
    }

    @Test
    void whatSalvageLeavesOverHasNoPriceFromIt() {
        Entry strip = new Entry("strip", List.of(new Part("Sickle", 1)), List.of(new Part("Fibre", 1)), true);
        Entry pan = recipe("pan", "Fibre", 1, "Pan", 1);

        assertThat(found(SICKLE, strip, pan, recipe("back", "Pan", 1, "Ore_Copper", 1)))
                .isEmpty();
    }

    @Test
    void whatTakesNoMetalIsASource() {
        assertThat(found(recipe("farm", "Dirt", 1, "Ore_Copper", 9))).isEmpty();
    }
}
