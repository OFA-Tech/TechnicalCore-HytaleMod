package net.ofatech.technicalcore.application.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.ofatech.technicalcore.api.TechnicalCoreApi;
import net.ofatech.technicalcore.application.addon.PipeRules;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.event.PlayerJoined;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.machine.BatteryType;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.FuelType;
import net.ofatech.technicalcore.domain.machine.GeneratorType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.model.PlayerInfo;
import net.ofatech.technicalcore.domain.pipe.PipeUse;
import net.ofatech.technicalcore.domain.result.ErrorType;
import net.ofatech.technicalcore.fakes.FakePlatform;
import net.ofatech.technicalcore.fakes.TestModPlatforms;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Builds every discovered component against fake ports: the "does it all resolve" test. */
class ModRuntimeTest {

    private final FakePlatform platform = new FakePlatform();
    private final ModRuntime runtime = new ModRuntime(platform, ModRuntimeTest.class.getClassLoader());

    @AfterEach
    void shutDown() {
        runtime.shutdown();
    }

    @Test
    void setupResolvesAndRegistersEveryComponent() {
        runtime.setup();

        assertThat(platform.commands.commands).containsKey("echo");
        assertThat(platform.connectedPublisher).isNotNull();
        assertThat(platform.log.contains("Set up on Fake")).isTrue();
    }

    @Test
    void gameEventsReachDiscoveredHandlers() {
        runtime.setup();
        PlayerInfo alice = platform.players.join("Alice");

        platform.connectedPublisher.publish(new PlayerJoined(alice));

        assertThat(platform.messenger.textsTo(alice.id())).containsExactly("Joined");
    }

    @Test
    void commandsRunThroughTheirSpec() {
        runtime.setup();
        PlayerInfo alice = platform.players.join("Alice");

        var ok = platform.commands.run("echo", alice, Map.of("text", "hello"));
        var empty = platform.commands.run("echo", alice, Map.of("text", " "));

        assertThat(ok.value().text()).contains("hello");
        assertThat(empty.error().type()).isEqualTo(ErrorType.VALIDATION);
        assertThat(platform.commands.commands.get("echo").spec().permission()).contains("echo");
    }

    @Test
    void apiIsAvailableOnlyBetweenSetupAndShutdown() {
        assertThat(TechnicalCoreApi.find()).isEmpty();
        assertThatThrownBy(TechnicalCoreApi::get).isInstanceOf(IllegalStateException.class);

        runtime.setup();
        TechnicalCoreApi api = TechnicalCoreApi.get();
        assertThat(api.apiVersion()).isEqualTo(TechnicalCoreApi.VERSION);

        runtime.shutdown();
        assertThat(TechnicalCoreApi.find()).isEmpty();
    }

    @Test
    void otherModsAddEntriesThroughTheApi() {
        runtime.setup();
        TechnicalCoreApi api = TechnicalCoreApi.get();

        api.machines()
                .add(
                        "mymod",
                        "mymod:saw",
                        0,
                        () -> new MachineType("Saw", List.of(new MachineType.Tier(1_000, 500, Map.of())), 0));
        api.generators().add("mymod", "mymod:wheel", 0, () -> new GeneratorType(1_000, 100));
        api.batteries().add("mymod", "mymod:cell", 0, () -> new BatteryType(1_000, 100));
        api.cables().add("mymod", "mymod:gold", 0, () -> new Cable(2_000, 50_000));
        api.fuels().add("mymod", "mymod:oil", 0, () -> new FuelType("Oil_Bucket", 60_000));
        api.upgrades().add("mymod", "mymod:speed", 0, () -> new UpgradeType("Upgrade_Speed", 50));

        assertThat(api.machines().find("mymod:saw")).isPresent();
        assertThat(api.generators().find("mymod:wheel")).isPresent();
        assertThat(api.batteries().find("mymod:cell")).isPresent();
        assertThat(api.cables().find("mymod:gold")).isPresent();
        assertThat(api.fuels().find("mymod:oil")).isPresent();
        assertThat(api.upgrades().find("mymod:speed")).isPresent();
    }

    @Test
    void ourOwnBlocksAreEntriesLikeAnyOther() {
        runtime.setup();
        TechnicalCoreApi api = TechnicalCoreApi.get();

        assertThat(api.generators().find("technicalcore:generator")).contains(new GeneratorType(1_000, 1_000));
        assertThat(api.cables().find("technicalcore:cable")).contains(new Cable(1_000, 10_000));
        assertThat(api.batteries().find("technicalcore:battery")).contains(new BatteryType(1_000_000, 2_000));
        MachineType furnace =
                api.machines().find("technicalcore:electric_furnace").orElseThrow();
        assertThat(furnace.bench()).isEqualTo("Furnace");
        assertThat(furnace.tier(1).watts()).isEqualTo(500);
        assertThat(furnace.tiers()).hasSize(2);
        assertThat(furnace.upgradeSlots()).isEqualTo(1);
        assertThat(api.upgrades().find("technicalcore:speed")).isPresent();
    }

    @Test
    void otherModsReachPlacedBlocksThroughTheApi() {
        runtime.setup();

        assertThat(TechnicalCoreApi.get().blocks()).isSameAs(platform.blocks);
    }

    @Test
    void protectionModsAnswerForPipesThroughTheApi() {
        runtime.setup();
        PipeUse use = new PipeUse(null, new BlockAddress("world", new BlockPos(1, 2, 3)));
        PipeRules rules = platform.lists.pipeRules();

        var guard = TechnicalCoreApi.get().guardPipes("claims", asked -> !asked.equals(use));
        assertThat(rules.allows(use, true, false)).isFalse();

        guard.close();
        assertThat(rules.allows(use, true, false)).isTrue();
    }

    @Test
    void otherModsHearEventsThroughTheApi() {
        runtime.setup();
        PlayerInfo alice = platform.players.join("Alice");
        List<PlayerInfo> heard = new ArrayList<>();
        var subscription = TechnicalCoreApi.get().events().subscribe(PlayerJoined.class, e -> heard.add(e.player()));

        platform.connectedPublisher.publish(new PlayerJoined(alice));
        subscription.close();
        platform.connectedPublisher.publish(new PlayerJoined(alice));

        assertThat(heard).containsExactly(alice);
    }

    @Test
    void modPlatformsBindOnlyWhenTheirModIsLoadedAndFailuresStayIsolated() {
        platform.mods.loaded.add(TestModPlatforms.WORKING);
        platform.mods.loaded.add(TestModPlatforms.BROKEN);
        runtime.setup();

        runtime.start();

        assertThat(platform.log.contains("Integrated with Test:Working")).isTrue();
        assertThat(platform.log.contains("Integration with Test:Broken failed")).isTrue();
        assertThat(platform.log.contains("Started!")).isTrue();
    }

    @Test
    void modPlatformsStayInactiveWhenTheirModIsMissing() {
        runtime.setup();

        runtime.start();

        assertThat(platform.log.contains("Test:Working is not installed")).isTrue();
        assertThat(platform.log.contains("Started!")).isFalse();
    }

    @Test
    void tasksAreScheduledAndRunOnceMoreAtShutdown() {
        runtime.setup();
        runtime.start();

        assertThat(platform.scheduler.entries).hasSize(1);
        platform.scheduler.runAll();
        assertThat(platform.playerData.flushes).isEqualTo(1);

        runtime.shutdown();
        assertThat(platform.scheduler.entries.getFirst().cancelled).isTrue();
        assertThat(platform.playerData.flushes).isEqualTo(2);
    }
}
