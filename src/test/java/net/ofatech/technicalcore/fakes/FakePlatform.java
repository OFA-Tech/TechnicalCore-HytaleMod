package net.ofatech.technicalcore.fakes;

import net.ofatech.controlcore.api.ClashesApi;
import net.ofatech.controlcore.api.SettingsApi;
import net.ofatech.technicalcore.api.BlocksApi;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.domain.ports.command.CommandRegistrar;
import net.ofatech.technicalcore.domain.ports.event.EventPublisher;
import net.ofatech.technicalcore.domain.ports.game.Messenger;
import net.ofatech.technicalcore.domain.ports.game.Permissions;
import net.ofatech.technicalcore.domain.ports.game.PlayerData;
import net.ofatech.technicalcore.domain.ports.game.Players;
import net.ofatech.technicalcore.domain.ports.game.Scheduler;
import net.ofatech.technicalcore.domain.ports.mods.MaterialValues;
import net.ofatech.technicalcore.domain.ports.mods.ModLookup;
import net.ofatech.technicalcore.domain.ports.platform.Platform;
import net.ofatech.technicalcore.domain.ports.platform.PortBinder;
import net.ofatech.technicalcore.domain.ports.system.Clock;
import net.ofatech.technicalcore.domain.ports.system.Log;

/** In-memory host used instead of Hytale in tests. */
public final class FakePlatform implements Platform {

    public final RecordingLog log = new RecordingLog();
    public final FakeClock clock = new FakeClock();
    public final FakePlayers players = new FakePlayers();
    public final FakeMessenger messenger = new FakeMessenger();
    public final FakePlayerData playerData = new FakePlayerData();
    public final FakeScheduler scheduler = new FakeScheduler();
    public final FakeCommandRegistrar commands = new FakeCommandRegistrar();
    public final FakeModLookup mods = new FakeModLookup();
    public final FakeClashes clashes = new FakeClashes();
    public final AddonLists lists = new AddonLists(clashes, log);
    public final FakeSettings settings = new FakeSettings();
    public final FakeBlocks blocks = new FakeBlocks();
    public EventPublisher connectedPublisher;

    @Override
    public String name() {
        return "Fake";
    }

    @Override
    public void bind(PortBinder binder) {
        binder.bind(Log.class, log);
        binder.bind(Clock.class, clock);
        binder.bind(Players.class, players);
        binder.bind(Messenger.class, messenger);
        binder.bind(Permissions.class, (player, node) -> true);
        binder.bind(PlayerData.class, playerData);
        binder.bind(Scheduler.class, scheduler);
        binder.bind(CommandRegistrar.class, commands);
        binder.bind(ModLookup.class, mods);
        binder.bind(ClashesApi.class, clashes);
        binder.bind(SettingsApi.class, settings.api);
        binder.bind(BlocksApi.class, blocks);
        binder.bind(AddonLists.class, lists);
        binder.bind(MaterialValues.class, net.ofatech.technicalcore.fakes.FakeMaterials.WATER);
    }

    @Override
    public void connect(EventPublisher publisher) {
        connectedPublisher = publisher;
    }
}
