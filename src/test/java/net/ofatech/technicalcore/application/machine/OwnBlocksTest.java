package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import net.ofatech.controlcore.domain.model.settings.SettingDefinition;
import net.ofatech.controlcore.domain.model.settings.SettingType;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.pipe.PipeUse;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rule.BlockView;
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

        assertThat(lists.sources().find("technicalcore:generator"))
                .contains(SourceType.of(PowerKind.ELECTRICITY, 2_500).capacity(2_500));
        assertThat(lists.lines().find("technicalcore:cable")).contains(LineType.of(PowerKind.ELECTRICITY, 7, 8));
        assertThat(lists.stores().find("technicalcore:battery")).contains(StoreType.of(PowerKind.ELECTRICITY, 9, 10));
        MachineType furnace =
                lists.machines().find("technicalcore:electric_furnace").orElseThrow();
        assertThat(furnace.tier(1).watts()).isEqualTo(3_000);
        assertThat(furnace.tier(2).watts()).isEqualTo(6_000);
        assertThat(furnace.tier(2).capacity()).isEqualTo(6_000);
        assertThat(lists.upgrades().find("technicalcore:speed"))
                .contains(UpgradeType.of("TechnicalCore_Upgrade_Speed", 75));
        assertThat(lists.sources().find("technicalcore:engine"))
                .contains(SourceType.turning(3_000, 120).capacity(6_000));
        assertThat(lists.converters().find("technicalcore:converter")).contains(ConverterType.of(1_000, 11, 12));
        assertThat(lists.pipes().find("technicalcore:pipe")).contains(PipeType.of(13, 14));
        assertThat(lists.tanks().find("technicalcore:tank")).contains(TankType.of(15));
    }

    /** What is in the buffer is lost when the block breaks. */
    @Test
    void aConverterLosesAtMostAThousandJoulesUnlessAnAdminMakesItStronger() {
        new OwnBlocks(lists, settings.api).setup(null);

        assertThat(lists.converters().find("technicalcore:converter")).contains(ConverterType.of(1_000, 1_000, 120));
        assertThat(lists.sources().find("technicalcore:engine"))
                .contains(SourceType.turning(1_000, 60).capacity(1_000));
    }

    @Test
    void everyValueASettingAllowsMakesAWorkingBlock() {
        new OwnBlocks(lists, settings.api).setup(null);
        assertThat(settings.registered).hasSize(22);

        for (boolean highest : new boolean[] {false, true}) {
            settings.registered.forEach((id, definition) -> settings.values.put(id, limit(definition, highest)));
            RecordingLog log = new RecordingLog();
            AddonLists fresh = new AddonLists(new FakeClashes(), log);

            new OwnBlocks(fresh, settings.api).setup(null);

            assertThat(log.contains("Skipped")).as("highest: " + highest).isFalse();
            assertThat(fresh.sources().all()).hasSize(6);
            assertThat(fresh.lines().all()).hasSize(1);
            assertThat(fresh.stores().all()).hasSize(1);
            assertThat(fresh.machines().all()).hasSize(1);
            assertThat(fresh.converters().all()).hasSize(1);
            assertThat(fresh.pipes().all()).hasSize(1);
            assertThat(fresh.tanks().all()).hasSize(1);
        }
    }

    @Test
    void theSourcesWithoutFuelFollowTheirOwnCause() {
        new OwnBlocks(lists, settings.api).setup(null);

        assertThat(reason("solar_panel")).isEqualTo("technicalcore.reason.night");
        assertThat(reason("windmill")).isEqualTo("technicalcore.reason.too_low");
        assertThat(reason("water_wheel")).isEqualTo("technicalcore.reason.no_flowing_water");
        SourceType crank = lists.sources().find("technicalcore:hand_crank").orElseThrow();
        assertThat(crank).isEqualTo(SourceType.turnedByHand(200, 30, 2_000));
    }

    private String reason(String source) {
        Surroundings around = new Surroundings() {
            @Override
            public int daylight() {
                return 0;
            }

            @Override
            public boolean openSky() {
                return true;
            }

            @Override
            public int height() {
                return 0;
            }

            @Override
            public Optional<Liquid> liquid(Face face) {
                return Optional.empty();
            }
        };
        return lists.sources()
                .find("technicalcore:" + source)
                .flatMap(SourceType::rule)
                .orElseThrow()
                .share(new BlockView(new BlockAddress("world", new BlockPos(0, 0, 0)), null, around))
                .reason();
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
