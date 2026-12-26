package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.protocol.FormattedMessage;
import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.Set;
import net.ofatech.sciencecore.api.MaterialsApi;
import net.ofatech.sciencecore.domain.model.material.Material;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.structure.Offset;
import net.ofatech.technicalcore.domain.structure.Pattern;
import net.ofatech.technicalcore.domain.structure.Wrong;
import org.junit.jupiter.api.Test;

/** What the status line of a machine says while it waits. A plain item needs the game's item list: in-game check 54. */
class MachinePageTest {

    private static final BlockPos MAIN = new BlockPos(0, 0, 0);
    private static final String KEY = "technicalcore.machine.missingIngredient";

    private final MaterialsApi materials = (MaterialsApi) Proxy.newProxyInstance(
            MaterialsApi.class.getClassLoader(),
            new Class<?>[] {MaterialsApi.class},
            (proxy, method, args) -> Optional.of(
                    Material.compound("test:oil", net.ofatech.controlcore.domain.model.text.Text.of("Oil"))));
    private final MachinePage page = new MachinePage(null, null, null, materials, null, null, null, null);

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

    @Test
    void aWrongPlaceSaysWhatBelongsThereAndWhereSeenFromTheFront() {
        Wrong air = new Wrong(MAIN, new Offset(-2, -1, 3), Set.of(Pattern.AIR), Wrong.Why.FORBIDDEN);

        FormattedMessage line = MachinePage.wrongLine(air).getFormattedMessage();

        assertThat(line.messageId).isEqualTo("technicalcore.structure.forbidden");
        FormattedMessage place = line.messageParams.get("place");
        assertThat(place.messageId).isEqualTo("technicalcore.structure.place");
        assertThat(place.messageParams.get("blocks").children[1].messageId)
                .isEqualTo("technicalcore.structure.nothing");
        assertThat(place.messageParams.get("sideways").messageId).isEqualTo("technicalcore.structure.left");
        assertThat(place.messageParams.get("vertical").messageId).isEqualTo("technicalcore.structure.down");
        assertThat(place.messageParams.get("depth").messageId).isEqualTo("technicalcore.structure.back");
    }

    @Test
    void aSwitchIsPlacedByTheCompass() {
        FormattedMessage place = MachinePage.place(new BlockPos(2, 1, -3)).getFormattedMessage();

        assertThat(java.util.Arrays.stream(place.children)
                        .map(part -> part.messageId)
                        .filter(id -> id != null))
                .containsExactly("technicalcore.ui.north", "technicalcore.ui.east", "technicalcore.structure.up");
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
