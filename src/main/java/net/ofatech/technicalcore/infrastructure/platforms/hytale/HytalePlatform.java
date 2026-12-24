package net.ofatech.technicalcore.infrastructure.platforms.hytale;

import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import net.ofatech.controlcore.api.ClashesApi;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.technicalcore.domain.ports.command.CommandRegistrar;
import net.ofatech.technicalcore.domain.ports.event.EventPublisher;
import net.ofatech.technicalcore.domain.ports.game.Messenger;
import net.ofatech.technicalcore.domain.ports.game.Permissions;
import net.ofatech.technicalcore.domain.ports.game.PlayerData;
import net.ofatech.technicalcore.domain.ports.game.Players;
import net.ofatech.technicalcore.domain.ports.game.Scheduler;
import net.ofatech.technicalcore.domain.ports.mods.ModLookup;
import net.ofatech.technicalcore.domain.ports.platform.Platform;
import net.ofatech.technicalcore.domain.ports.platform.PortBinder;
import net.ofatech.technicalcore.domain.ports.system.Clock;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.infrastructure.persistence.JsonPlayerDataStore;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.command.HytaleCommandRegistrar;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.event.HytaleGameEvents;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.log.HytaleLog;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.mods.HytaleModLookup;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.player.HytaleMessenger;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.player.HytalePermissions;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.player.HytalePlayers;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.world.HytaleScheduler;
import net.ofatech.technicalcore.infrastructure.system.SystemClock;

/** Translates the Hytale server API into our ports. Built from the plugin instance. */
public final class HytalePlatform implements Platform {

    private final JavaPlugin plugin;

    public HytalePlatform(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String name() {
        return "Hytale";
    }

    @Override
    public void bind(PortBinder binder) {
        Log log = new HytaleLog(plugin.getLogger());
        HytalePlayers players = new HytalePlayers();
        binder.bind(Log.class, log);
        binder.bind(Clock.class, new SystemClock());
        binder.bind(Players.class, players);
        binder.bind(Messenger.class, new HytaleMessenger());
        binder.bind(Permissions.class, new HytalePermissions());
        binder.bind(Scheduler.class, new HytaleScheduler(plugin.getTaskRegistry(), log));
        binder.bind(
                PlayerData.class,
                new JsonPlayerDataStore(plugin.getDataDirectory().resolve("players.json"), log));
        binder.bind(
                CommandRegistrar.class,
                new HytaleCommandRegistrar(plugin.getCommandRegistry(), plugin.getBasePermission(), log));
        binder.bind(ModLookup.class, new HytaleModLookup());
        binder.bind(ClashesApi.class, ControlCoreApi.get().clashes());
    }

    @Override
    public void connect(EventPublisher publisher) {
        new HytaleGameEvents(plugin.getEventRegistry(), publisher).register();
    }
}
