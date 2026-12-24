package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.controlcore.domain.model.settings.SettingDefinition;
import net.ofatech.controlcore.domain.model.settings.SettingType;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.BatteryType;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.GeneratorType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.pipe.PipeUse;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rotation.EngineType;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeSettings;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class OwnBlocksTest {

    private final FakeSettings settings = new FakeSettings();
    private final AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());

    @Test
    void adminsChangeTheNumbersOfOurBlocks() {
        settings.values.put("technicalcore:generator-watts", 2_500);
        settings.values.put("technicalcore:cable-joules", 7);
        settings.values.put("technicalcore:cable-watts", 8);
        settings.values.put("technicalcore:battery-joules", 9);
        settings.values.put("technicalcore:battery-watts", 10);
        settings.values.put("technicalcore:furnace-watts", 3_000);
        settings.values.put("technicalcore:speed-percent", 75);
        settings.values.put("technicalcore:engine-force", 3_000);
        settings.values.put("technicalcore:engine-speed", 120);
        settings.values.put("technicalcore:converter-force", 11);
        settings.values.put("technicalcore:converter-speed", 12);
        settings.values.put("technicalcore:pipe-items", 13);
        settings.values.put("technicalcore:pipe-litres", 14);
        settings.values.put("technicalcore:tank-litres", 15);

        new OwnBlocks(lists, settings.api).setup(null);

        assertThat(lists.generators().find("technicalcore:generator")).contains(new GeneratorType(2_500, 2_500));
        assertThat(lists.cables().find("technicalcore:cable")).contains(new Cable(7, 8));
        assertThat(lists.batteries().find("technicalcore:battery")).contains(new BatteryType(9, 10));
        MachineType furnace =
                lists.machines().find("technicalcore:electric_furnace").orElseThrow();
        assertThat(furnace.tier(1).watts()).isEqualTo(3_000);
        assertThat(furnace.tier(2).watts()).isEqualTo(6_000);
        assertThat(furnace.tier(2).capacity()).isEqualTo(6_000);
        assertThat(lists.upgrades().find("technicalcore:speed"))
                .contains(new UpgradeType("TechnicalCore_Upgrade_Speed", 75));
        assertThat(lists.engines().find("technicalcore:engine")).contains(new EngineType(6_000, 3_000, 120));
        assertThat(lists.converters().find("technicalcore:converter")).contains(new ConverterType(1_000, 11, 12));
        assertThat(lists.pipes().find("technicalcore:pipe")).contains(new PipeType(13, 14));
        assertThat(lists.tanks().find("technicalcore:tank")).contains(new TankType(15));
    }

    /** What is in the buffer is lost when the block breaks. */
    @Test
    void aConverterLosesAtMostAThousandJoulesUnlessAnAdminMakesItStronger() {
        new OwnBlocks(lists, settings.api).setup(null);

        assertThat(lists.converters().find("technicalcore:converter")).contains(new ConverterType(1_000, 1_000, 120));
        assertThat(lists.engines().find("technicalcore:engine")).contains(new EngineType(1_000, 1_000, 60));
    }

    @Test
    void everyValueASettingAllowsMakesAWorkingBlock() {
        new OwnBlocks(lists, settings.api).setup(null);
        assertThat(settings.registered).hasSize(15);

        for (boolean highest : new boolean[] {false, true}) {
            settings.registered.forEach((id, definition) -> settings.values.put(id, limit(definition, highest)));
            RecordingLog log = new RecordingLog();
            AddonLists fresh = new AddonLists(new FakeClashes(), log);

            new OwnBlocks(fresh, settings.api).setup(null);

            assertThat(log.contains("Skipped")).as("highest: " + highest).isFalse();
            assertThat(fresh.generators().all()).hasSize(1);
            assertThat(fresh.machines().all()).hasSize(1);
            assertThat(fresh.engines().all()).hasSize(1);
            assertThat(fresh.converters().all()).hasSize(1);
            assertThat(fresh.pipes().all()).hasSize(1);
            assertThat(fresh.tanks().all()).hasSize(1);
        }
    }

    private static Object limit(SettingDefinition<?> definition, boolean highest) {
        return definition.type() instanceof SettingType.IntegerType type
                ? (Object) (highest ? type.max() : type.min())
                : (Object) highest;
    }

    @Test
    void theSwitchForChestsIsOnAndWorksWithoutARestart() {
        PipeUse chest = new PipeUse(null, new BlockAddress("world", new BlockPos(0, 0, 0)));
        new OwnBlocks(lists, settings.api).setup(null);
        assertThat(lists.pipeRules().allows(chest, false, true)).isTrue();

        settings.values.put("technicalcore:pipe-pulls-from-chests", false);
        assertThat(lists.pipeRules().allows(chest, false, true)).isFalse();
    }
}
