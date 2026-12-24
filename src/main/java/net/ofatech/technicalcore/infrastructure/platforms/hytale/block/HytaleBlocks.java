package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.server.core.event.events.ShutdownEvent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.Universe;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.domain.ports.game.Messenger;
import net.ofatech.technicalcore.domain.ports.game.Permissions;
import net.ofatech.technicalcore.domain.ports.system.Log;

/** Registers our block data and everything that works on it. */
public final class HytaleBlocks {

    /** The name block asset files use for {@link OwnBlock}. Saved worlds contain it, so it never changes. */
    private static final String COMPONENT = "TechnicalCoreBlock";

    private static final int STOP_SECONDS = 10;

    private final JavaPlugin plugin;
    private final AddonLists lists;
    private final Permissions permissions;
    private final Messenger messenger;
    private final Log log;

    public HytaleBlocks(JavaPlugin plugin, AddonLists lists, Permissions permissions, Messenger messenger, Log log) {
        this.plugin = plugin;
        this.lists = lists;
        this.permissions = permissions;
        this.messenger = messenger;
        this.log = log;
    }

    public void register() {
        HytaleItems items = new HytaleItems();
        var blocks = plugin.getChunkStoreRegistry();
        var type = blocks.registerComponent(OwnBlock.class, COMPONENT, OwnBlock.CODEC);
        var worldBlocks = blocks.registerResource(WorldBlocks.class, () -> new WorldBlocks(lists, items, log));
        blocks.registerSystem(new BlockSystems.Presence(type, worldBlocks, lists, items, log));
        blocks.registerSystem(new BlockSystems.Replaced(type, worldBlocks));
        blocks.registerSystem(new BlockSystems.ReplacedStored(type));
        blocks.registerSystem(new BlockSystems.Unloading(worldBlocks));
        blocks.registerSystem(new BlockSystems.Ticking(worldBlocks));

        var guard = new GuardSystems.Guard(worldBlocks, permissions, messenger, plugin.getBasePermission() + ".admin");
        var entities = plugin.getEntityStoreRegistry();
        entities.registerSystem(new GuardSystems.Breaking(guard));
        entities.registerSystem(new GuardSystems.Damaging(guard));
        entities.registerSystem(new GuardSystems.DamagingByNobody(guard));
        entities.registerSystem(new GuardSystems.Placing(guard));

        // Right before Hytale stops the worlds, which is the last moment a change is still saved.
        plugin.getEventRegistry().register((short) (ShutdownEvent.SHUTDOWN_WORLDS - 1), ShutdownEvent.class, event -> {
            for (var world : Universe.get().getWorlds().values()) {
                try {
                    CompletableFuture.runAsync(
                                    () -> world.getChunkStore()
                                            .getStore()
                                            .getResource(worldBlocks)
                                            .saveAll(),
                                    world)
                            .orTimeout(STOP_SECONDS, TimeUnit.SECONDS)
                            .join();
                } catch (RuntimeException e) {
                    log.error("Could not save the blocks of world " + world.getName(), e);
                }
            }
        });
    }
}
