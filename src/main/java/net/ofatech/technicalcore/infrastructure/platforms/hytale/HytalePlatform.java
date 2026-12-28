package net.ofatech.technicalcore.infrastructure.platforms.hytale;

import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.controlcore.api.ClashesApi;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.SettingsApi;
import net.ofatech.sciencecore.api.MaterialsApi;
import net.ofatech.sciencecore.api.ScienceCoreApi;
import net.ofatech.sciencecore.domain.event.MaterialChanged;
import net.ofatech.sciencecore.domain.model.material.MaterialValue;
import net.ofatech.technicalcore.api.BlocksApi;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.machine.PlayerNames;
import net.ofatech.technicalcore.application.medicine.Medicine;
import net.ofatech.technicalcore.domain.event.Subscription;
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
import net.ofatech.technicalcore.infrastructure.persistence.JsonPlayerDataStore;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.block.HytaleBlocks;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.command.HytaleCommandRegistrar;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.event.HytaleGameEvents;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.log.HytaleLog;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.medicine.ScienceCare;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.medicine.TreatInteraction;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.mods.HytaleModLookup;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.player.HytaleMessenger;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.player.HytalePermissions;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.player.HytalePlayers;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.world.HytaleScheduler;
import net.ofatech.technicalcore.infrastructure.system.SystemClock;

/** Translates the Hytale server API into our ports. Built from the plugin instance. */
public final class HytalePlatform implements Platform {

    private final JavaPlugin plugin;
    private HytaleBlocks blocks;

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
        Messenger messenger = new HytaleMessenger();
        Permissions permissions = new HytalePermissions();
        ClashesApi clashes = ControlCoreApi.get().clashes();
        AddonLists lists = new AddonLists(
                clashes, log, liquid -> heatingValue(ScienceCoreApi.get().materials(), liquid));
        binder.bind(Log.class, log);
        binder.bind(Clock.class, new SystemClock());
        binder.bind(Players.class, players);
        binder.bind(Messenger.class, messenger);
        binder.bind(Permissions.class, permissions);
        binder.bind(Scheduler.class, new HytaleScheduler(plugin.getTaskRegistry(), log));
        PlayerData playerData =
                new JsonPlayerDataStore(plugin.getDataDirectory().resolve("players.json"), log);
        binder.bind(PlayerData.class, playerData);
        binder.bind(
                CommandRegistrar.class,
                new HytaleCommandRegistrar(plugin.getCommandRegistry(), plugin.getBasePermission(), log));
        binder.bind(ModLookup.class, new HytaleModLookup());
        binder.bind(ClashesApi.class, clashes);
        binder.bind(SettingsApi.class, ControlCoreApi.get().settings());
        binder.bind(AddonLists.class, lists);
        binder.bind(MaterialValues.class, new MaterialValues() {
            @Override
            public Optional<Double> warmPerKg(String materialId) {
                return materialValue(materialId, "sciencecore:heat-to-melting-point");
            }

            @Override
            public Optional<Double> meltPerKg(String materialId) {
                return materialValue(materialId, "sciencecore:heat-of-melting");
            }

            @Override
            public Optional<Double> meltingPointKelvin(String materialId) {
                return materialValue(materialId, "sciencecore:melting-point");
            }

            @Override
            public Optional<Double> evaporationPerKg(String materialId) {
                return materialValue(materialId, "sciencecore:heat-of-evaporation");
            }

            @Override
            public Optional<Double> specificHeat(String materialId) {
                return materialValue(materialId, "sciencecore:specific-heat");
            }

            @Override
            public Optional<Double> boilingPointKelvin(String materialId) {
                return materialValue(materialId, "sciencecore:boiling-point");
            }

            @Override
            public Subscription watch(Consumer<String> changed) {
                var watched = ScienceCoreApi.get()
                        .events()
                        .subscribe(MaterialChanged.class, event -> changed.accept(event.materialId()));
                return watched::close;
            }

            private Optional<Double> materialValue(String materialId, String kind) {
                return ScienceCoreApi.get().materials().value(materialId, kind).map(MaterialValue::low);
            }
        });
        blocks = new HytaleBlocks(
                plugin,
                lists,
                ScienceCoreApi.get().materials(),
                ControlCoreApi.get().hub().pages(),
                permissions,
                new PlayerNames(players, playerData),
                log);
        binder.bind(BlocksApi.class, blocks.api());
        TreatInteraction.use(new Medicine(new ScienceCare(ScienceCoreApi.get().radiation()), log), messenger);
        plugin.getCodecRegistry(Interaction.CODEC)
                .register(TreatInteraction.TYPE, TreatInteraction.class, TreatInteraction.CODEC);
    }

    @Override
    public void connect(EventPublisher publisher) {
        new HytaleGameEvents(plugin.getEventRegistry(), publisher).register();
        blocks.register(publisher);
    }

    /** @return megajoules a litre of the liquid gives, the low end if ScienceCore has a range */
    static Optional<Double> heatingValue(MaterialsApi materials, String liquid) {
        return materials
                .value(liquid, "sciencecore:higher-heating-value-volume")
                .map(value -> value.low());
    }
}
