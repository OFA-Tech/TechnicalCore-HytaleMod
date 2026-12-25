package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.protocol.FormattedMessage;
import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.Set;
import net.ofatech.sciencecore.api.MaterialsApi;
import net.ofatech.sciencecore.domain.model.material.Material;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import org.junit.jupiter.api.Test;

/** What the status line of a machine says while it waits for an ingredient. */
class MachinePageTest {

    private static final String KEY = "technicalcore.machine.missingIngredient";

    private final MaterialsApi materials = (MaterialsApi) Proxy.newProxyInstance(
            MaterialsApi.class.getClassLoader(),
            new Class<?>[] {MaterialsApi.class},
            (proxy, method, args) -> Optional.of(
                    Material.compound("test:oil", net.ofatech.controlcore.domain.model.text.Text.of("Oil"))));
    private final MachinePage page = new MachinePage(null, null, null, materials, null, null, null);

    @Test
    void anItemIsNamedByItsIdWhileTheGameDoesNotKnowIt() {
        assertThat(item(Readout.Missing.of(ItemMatch.item("Ingredient_Bar_Iron"))).rawText)
                .isEqualTo("Ingredient_Bar_Iron");
    }

    @Test
    void aResourceTypeIsShownByItsIdWithSpaces() {
        assertThat(item(Readout.Missing.of(ItemMatch.resourceType("Wood_Planks"))).rawText)
                .isEqualTo("Wood Planks");
    }

    @Test
    void aLiquidIsNamedAsItsMaterial() {
        assertThat(item(Readout.Missing.of(new ContentAmount(ContentKind.LIQUIDS, "test:oil", 100))).rawText)
                .isEqualTo("Oil");
    }

    private FormattedMessage item(Readout.Missing missing) {
        Readout waiting = Readout.simple(
                        BlockKind.MACHINE, "test:press", Access.NOBODY, Set.of(), Readout.State.IDLE, 0, 0, 0)
                .withReason(KEY)
                .withMissing(missing);
        FormattedMessage line = page.stateLine(waiting).getFormattedMessage();
        assertThat(line.messageId).isEqualTo(KEY);
        return line.messageParams.get("item");
    }
}
