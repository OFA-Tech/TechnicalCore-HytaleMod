package net.ofatech.technicalcore.application.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import net.ofatech.technicalcore.api.TechnicalCoreApi;
import net.ofatech.technicalcore.application.addon.PipeRules;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.event.PlayerJoined;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.FuelType;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.model.PlayerInfo;
import net.ofatech.technicalcore.domain.pipe.PipeUse;
import net.ofatech.technicalcore.domain.result.ErrorType;
import net.ofatech.technicalcore.fakes.FakePlatform;
import net.ofatech.technicalcore.fakes.TestComponents;
import net.ofatech.technicalcore.fakes.TestModPlatforms;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Builds every discovered component against fake ports: the "does it all resolve" test. */
class ModRuntimeTest {

    private final FakePlatform platform = new FakePlatform();
    private long nanos;
    private final ModRuntime runtime = new ModRuntime(platform, ModRuntimeTest.class.getClassLoader(), () -> nanos);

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
        assertThat(api.apiVersion()).isEqualTo("1.0.0");
        assertThat(TechnicalCoreApi.find()).containsSame(api);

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
                        () -> MachineType.of("Saw", List.of(MachineType.Tier.of(1_000, 500, Map.of())), 0));
        api.sources()
                .add(
                        "mymod",
                        "mymod:wheel",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 100).capacity(1_000));
        api.stores().add("mymod", "mymod:cell", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000, 100));
        api.lines().add("mymod", "mymod:gold", 0, () -> LineType.of(PowerKind.ELECTRICITY, 2_000, 50_000));
        api.fuels().add("mymod", "mymod:oil", 0, () -> FuelType.of("Oil_Bucket", 60_000));
        api.upgrades().add("mymod", "mymod:speed", 0, () -> UpgradeType.of("Upgrade_Speed", 50));

        assertThat(api.machines().find("mymod:saw")).isPresent();
        assertThat(api.sources().find("mymod:wheel")).isPresent();
        assertThat(api.stores().find("mymod:cell")).isPresent();
        assertThat(api.lines().find("mymod:gold")).isPresent();
        assertThat(api.fuels().find("mymod:oil")).isPresent();
        assertThat(api.upgrades().find("mymod:speed")).isPresent();
        assertThat(api.machines().all()).containsKey("mymod:saw");
    }

    @Test
    void ourOwnBlocksAreEntriesLikeAnyOther() {
        runtime.setup();
        TechnicalCoreApi api = TechnicalCoreApi.get();

        assertThat(api.sources().find("technicalcore:generator"))
                .contains(SourceType.of(PowerKind.ELECTRICITY, 1_000)
                        .capacity(1_000)
                        .fuelTank(10_000));
        assertThat(api.lines().find("technicalcore:cable")).contains(LineType.of(PowerKind.ELECTRICITY, 1_000, 10_000));
        assertThat(api.stores().find("technicalcore:battery"))
                .contains(StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 2_000));
        MachineType furnace =
                api.machines().find("technicalcore:electric_furnace").orElseThrow();
        assertThat(furnace.bench()).isEqualTo("Furnace");
        assertThat(furnace.tier(1).watts()).isEqualTo(500);
        assertThat(furnace.tiers()).hasSize(2);
        assertThat(furnace.upgradeSlots()).isEqualTo(2);
        assertThat(api.upgrades().find("technicalcore:speed")).isPresent();
    }

    @Test
    void everyListOfTheApiIsTheListOurBlocksUse() {
        runtime.setup();
        TechnicalCoreApi api = TechnicalCoreApi.get();

        assertThat(api.machines()).isSameAs(platform.lists.machines());
        assertThat(api.sources()).isSameAs(platform.lists.sources());
        assertThat(api.users()).isSameAs(platform.lists.users());
        assertThat(api.diggers()).isSameAs(platform.lists.diggers());
        assertThat(api.signals()).isSameAs(platform.lists.signals());
        assertThat(api.stores()).isSameAs(platform.lists.stores());
        assertThat(api.lines()).isSameAs(platform.lists.lines());
        assertThat(api.fuels()).isSameAs(platform.lists.fuels());
        assertThat(api.upgrades()).isSameAs(platform.lists.upgrades());
        assertThat(api.recipes()).isSameAs(platform.lists.recipes());
        assertThat(api.converters()).isSameAs(platform.lists.converters());
        assertThat(api.pipes()).isSameAs(platform.lists.pipes());
        assertThat(api.tanks()).isSameAs(platform.lists.tanks());
        assertThat(api.contentEnergies()).isSameAs(platform.lists.contentEnergies());
        assertThat(api.contentKinds()).isSameAs(platform.lists.contentKinds());
        assertThat(api.powerKinds()).isSameAs(platform.lists.powerKinds());
        assertThat(api.sunStrengths()).isSameAs(platform.lists.sunStrengths());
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
        assertThat(platform.log.contains("TestModPlatforms$Nameless")).isTrue();
        assertThat(platform.log.contains("TestModPlatforms$Unloadable")).isTrue();
        assertThat(platform.log.contains("Started!")).isTrue();
    }

    @Test
    void modPlatformsStayInactiveWhenTheirModIsMissing() {
        runtime.setup();

        runtime.start();

        assertThat(platform.log.contains("Test:Working is not installed")).isTrue();
        assertThat(platform.log.contains("Started!")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {TestComponents.Thrower.LINKAGE, TestComponents.Thrower.STACK, TestComponents.Thrower.ASSERTION})
    void aModuleThatFailsToShutDownCostsNoOtherCleanUp(String failure) {
        platform.mods.loaded.add(failure);
        runtime.setup();

        runtime.shutdown();

        assertCleanedUp();
        assertThat(platform.log.contains("Failed to shut down module Thrower")).isTrue();
    }

    @Test
    void theMachinesOwnErrorIsPassedOnAfterTheCleanUp() {
        platform.mods.loaded.add(TestComponents.Thrower.MEMORY);
        runtime.setup();

        assertThatThrownBy(runtime::shutdown).isInstanceOf(OutOfMemoryError.class);

        assertCleanedUp();
    }

    private void assertCleanedUp() {
        assertThat(platform.log.contains("Quiet shut down")).isTrue();
        PlayerInfo alice = platform.players.join("Alice");
        platform.connectedPublisher.publish(new PlayerJoined(alice));
        assertThat(platform.messenger.textsTo(alice.id())).isEmpty();
    }

    @Test
    void aCancelOrACloseThatThrowsSkipsNoOtherCleanUp() {
        runtime.setup();
        runtime.start();
        AtomicBoolean closed = new AtomicBoolean();
        runtime.scheduled.addFirst(() -> {
            throw new IllegalStateException("no cancel");
        });
        runtime.subscriptions.addFirst(() -> {
            throw new NoClassDefFoundError("at/example/Gone");
        });
        runtime.subscriptions.add(() -> closed.set(true));

        runtime.shutdown();

        assertThat(platform.scheduler.entries.getFirst().cancelled).isTrue();
        assertThat(closed).isTrue();
        assertCleanedUp();
    }

    @Test
    void aLogThatFailsSkipsNoOtherCleanUp() {
        runtime.setup();
        AtomicBoolean closed = new AtomicBoolean();
        runtime.subscriptions.addFirst(() -> {
            throw new IllegalStateException("no close");
        });
        runtime.subscriptions.add(() -> closed.set(true));
        platform.log.errorFails = true;

        runtime.shutdown();

        assertThat(closed).isTrue();
    }

    @Test
    void theDefaultClockIsTheOneThatNeverGoesBack() {
        long before = System.nanoTime();

        long read = new ModRuntime(platform, ModRuntimeTest.class.getClassLoader()).nanos.getAsLong();

        assertThat(read).isBetween(before, System.nanoTime());
    }

    @Test
    void laterErrorsOfTheMachineAreKeptWithTheFirst() {
        runtime.setup();
        OutOfMemoryError first = new OutOfMemoryError();
        InternalError second = new InternalError();
        runtime.scheduled.add(() -> {
            throw first;
        });
        runtime.subscriptions.add(() -> {
            throw second;
        });
        // The same one again must not be added to itself.
        runtime.subscriptions.add(() -> {
            throw first;
        });

        assertThatThrownBy(runtime::shutdown).isSameAs(first).hasSuppressedException(second);
    }

    @Test
    void aTaskThatKeepsFailingIsLoggedInFullOnceAndThenOneLineAMinute() {
        platform.playerData.flushFails = true;
        runtime.setup();
        runtime.start();

        platform.scheduler.runAll();
        platform.scheduler.runAll();
        nanos += 59_000_000_000L;
        platform.scheduler.runAll();
        nanos += 1_000_000_000L;
        platform.scheduler.runAll();
        platform.scheduler.runAll();

        assertThat(platform.log.lines.stream().filter(line -> line.contains("PlayerDataFlushTask")))
                .satisfiesExactly(
                        line -> assertThat(line).startsWith("ERROR Failed to run task"),
                        line -> assertThat(line)
                                .startsWith("WARN Still failing to run task")
                                .contains("disk full"));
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
