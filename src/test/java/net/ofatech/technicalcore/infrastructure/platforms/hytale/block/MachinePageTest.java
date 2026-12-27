package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.protocol.FormattedMessage;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.ofatech.controlcore.domain.model.PlayerId;
import net.ofatech.controlcore.domain.model.frequency.Frequency;
import net.ofatech.sciencecore.api.MaterialsApi;
import net.ofatech.sciencecore.domain.model.material.Material;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.signal.SwitchChoice;
import net.ofatech.technicalcore.domain.structure.Offset;
import net.ofatech.technicalcore.domain.structure.Pattern;
import net.ofatech.technicalcore.domain.structure.Wrong;
import net.ofatech.technicalcore.fakes.FakeFrequencies;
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
    private final MachinePage page = new MachinePage(null, null, null, materials, null, null, null, null, null);

    @Test
    void aSenderHasItsOwnButtonOutsideTheMachineOnlyControls() throws Exception {
        String layout = Files.readString(Path.of("src/main/resources/Common/UI/Custom/Pages/TechnicalCore/Machine.ui"));
        String beforeStock = layout.substring(0, layout.indexOf("Group #Stock {"));
        assertThat(beforeStock).containsPattern("(?s)#Source\\s*\\{[^}]*}\\s*}\\s*[^\\n]*#SendFrequency\\s*\\{");
    }

    private static List<SwitchChoice> many(int switches, int frequencies) {
        List<SwitchChoice> all = new ArrayList<>();
        for (int i = 0; i < switches; i++) {
            all.add(new SwitchChoice(new BlockPos(i, 0, 0), "test:switch"));
        }
        for (int i = 0; i < frequencies; i++) {
            all.add(new SwitchChoice(null, "F" + i, "f" + i));
        }
        return all;
    }

    @Test
    void manySwitchesDoNotPushFrequenciesOut() {
        var listed = MachinePage.listed(many(60, 3), null, null);
        assertThat(listed.shown()).filteredOn(SwitchChoice::isFrequency).hasSize(3);
        assertThat(listed.shown()).hasSize(53);
        assertThat(listed.hiddenSwitches()).isEqualTo(10);
        assertThat(listed.hiddenFrequencies()).isZero();
    }

    @Test
    void manyFrequenciesDoNotPushSwitchesOut() {
        var listed = MachinePage.listed(many(3, 60), null, null);
        assertThat(listed.shown()).filteredOn(each -> !each.isFrequency()).hasSize(3);
        assertThat(listed.hiddenFrequencies()).isEqualTo(10);
        assertThat(listed.hiddenSwitches()).isZero();
    }

    @Test
    void onlyTheFiftyFirstOfAKindIsCountedAsHidden() {
        var fifty = MachinePage.listed(many(50, 50), null, null);
        assertThat(fifty.hiddenSwitches()).isZero();
        assertThat(fifty.hiddenFrequencies()).isZero();
        var more = MachinePage.listed(many(51, 51), null, null);
        assertThat(more.hiddenSwitches()).isEqualTo(1);
        assertThat(more.hiddenFrequencies()).isEqualTo(1);
    }

    @Test
    void theCurrentLinkShowsWhereverItIsInTheList() {
        var bySwitch = MachinePage.listed(many(60, 0), new BlockPos(55, 0, 0), null);
        assertThat(bySwitch.shown()).extracting(SwitchChoice::at).contains(new BlockPos(55, 0, 0));
        assertThat(bySwitch.hiddenSwitches()).isEqualTo(9);
        var byFrequency = MachinePage.listed(many(0, 60), null, "f55");
        assertThat(byFrequency.shown()).extracting(SwitchChoice::frequency).contains("f55");
        assertThat(byFrequency.hiddenFrequencies()).isEqualTo(9);
    }

    @Test
    void anAdminNeverSeesAnotherPlayersPrivateFrequencyName() {
        UUID owner = new UUID(1, 2);
        UUID admin = new UUID(3, 4);
        Frequency frequency = new Frequency("line", PlayerId.of(owner), "Owner only", true, Instant.EPOCH);
        var frequencies = new FakeFrequencies(frequency);
        frequencies.admin(PlayerId.of(admin));
        var screen = new MachinePage(null, null, null, materials, null, ignored -> true, null, frequencies, null);

        assertThat(screen.frequencyName("line", admin).getFormattedMessage().messageId)
                .isEqualTo("technicalcore.ui.sourceFrequency");

        frequencies.add(frequency.open(false));

        FormattedMessage hidden = screen.frequencyName("line", admin).getFormattedMessage();
        assertThat(hidden.messageId).isEqualTo("technicalcore.ui.privateFrequency");
        assertThat(hidden.params).isNullOrEmpty();
        assertThat(hidden.messageParams).isNullOrEmpty();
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
