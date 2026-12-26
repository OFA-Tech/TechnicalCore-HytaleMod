package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.server.core.inventory.MaterialQuantity;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import org.junit.jupiter.api.Test;

/** What a bench recipe's input is called when a machine lacks it. */
class HytaleBlockHostTagTest {

    @Test
    void anInputNamedByATagIsReportedByItsTag() {
        assertThat(HytaleBlockHost.named(new MaterialQuantity(null, null, "Family=Seeds", 1, null)))
                .isEqualTo(ItemMatch.tag("Family=Seeds"));
    }

    @Test
    void aTagWithoutAValueHasNoNameToShow() {
        assertThat(HytaleBlockHost.named(new MaterialQuantity(null, null, "Seeds", 1, null)))
                .isNull();
    }
}
