package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ItemMatchTest {

    private static final ItemMatch.Subject WHEAT_SEEDS = new ItemMatch.Subject() {
        @Override
        public String item() {
            return "Plant_Seeds_Wheat";
        }

        @Override
        public boolean isMaterial(String materialId, String form) {
            return materialId.equals("controlcore:wheat") && form.equals("seed");
        }

        @Override
        public boolean hasTag(String key, String value) {
            return key.equals("Family") && value.equals("Seeds");
        }

        @Override
        public boolean hasResourceType(String id) {
            return id.equals("Seeds_Any");
        }
    };

    @Test
    void anItemIsNamedInFourWays() {
        assertThat(ItemMatch.item("Plant_Seeds_Wheat").matches(WHEAT_SEEDS)).isTrue();
        assertThat(ItemMatch.material("controlcore:wheat", "seed").matches(WHEAT_SEEDS))
                .isTrue();
        assertThat(ItemMatch.tag("Family=Seeds").matches(WHEAT_SEEDS)).isTrue();
        assertThat(ItemMatch.resourceType("Seeds_Any").matches(WHEAT_SEEDS)).isTrue();

        assertThat(ItemMatch.item("Plant_Seeds_Corn").matches(WHEAT_SEEDS)).isFalse();
        assertThat(ItemMatch.material("controlcore:wheat", "bar").matches(WHEAT_SEEDS))
                .isFalse();
        assertThat(ItemMatch.tag("Family=Ores").matches(WHEAT_SEEDS)).isFalse();
        assertThat(ItemMatch.resourceType("Rocks").matches(WHEAT_SEEDS)).isFalse();
    }
}
