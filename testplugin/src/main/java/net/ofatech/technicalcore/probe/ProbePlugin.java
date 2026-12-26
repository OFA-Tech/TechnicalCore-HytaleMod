package net.ofatech.technicalcore.probe;

import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.event.events.ShutdownEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockComponentSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.permissions.PermissionsModule;
import java.util.List;
import net.ofatech.controlcore.api.ControlCoreApi;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.annotation.Nonnull;

/** Throwaway plugin that answers the ten questions in section 10 of the machine and electric power design. */
public final class ProbePlugin extends JavaPlugin {

    public ProbePlugin(@Nonnull JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        ProbeBlock.type =
                getChunkStoreRegistry().registerComponent(ProbeBlock.class, "TechnicalCoreProbe", ProbeBlock.CODEC);
        getChunkStoreRegistry().registerSystem(new ProbeSystems.Replaced());
        getChunkStoreRegistry().registerSystem(new ProbeSystems.ReplacedStored());
        getChunkStoreRegistry().registerSystem(new ProbeSystems.Unloading());
        getChunkStoreRegistry().registerSystem(new ProbeCost());
        getEntityStoreRegistry().registerSystem(new ProbeSystems.DenyPlace());
        getEntityStoreRegistry().registerSystem(new ShipCommands.Sailing());
        getEntityStoreRegistry().registerSystem(new LookProbe.Watching());
        getEventRegistry()
                .register(PlayerDisconnectEvent.class, event -> LookProbe.forget(event.getPlayerRef().getUuid()));
        getEventRegistry().register((short) (ShutdownEvent.SHUTDOWN_WORLDS - 1), ShutdownEvent.class, event -> markStop());
        getCommandRegistry().registerCommand(new ProbeCommands());
        var probe = new ProbeScreen(
                player -> PermissionsModule.get().hasPermission(player.value(), "technicalcore.probe"),
                () -> List.copyOf(Universe.get().getWorlds().keySet()),
                (player, line) -> ProbeScreen.asPlayer(player.value(), line));
        ControlCoreApi.get().hub().pages().register("technicalcoreprobe", 0, probe.page());
    }

    /** Check 2: one write in every loaded area right before Hytale stops the worlds. */
    private static void markStop() {
        for (var world : Universe.get().getWorlds().values()) {
            CompletableFuture.runAsync(() -> markStop(world.getChunkStore().getStore()), world)
                    .orTimeout(10, TimeUnit.SECONDS)
                    .join();
        }
    }

    private static void markStop(Store<ChunkStore> store) {
        store.forEachChunk(BlockComponentSection.getComponentType(), (chunk, buffer) -> {
            for (int i = 0; i < chunk.size(); i++) {
                ProbeSystems.forEachProbe(
                        store, chunk.getComponent(i, BlockComponentSection.getComponentType()), probe -> {
                            probe.stopMark++;
                            return true;
                        });
            }
        });
    }
}