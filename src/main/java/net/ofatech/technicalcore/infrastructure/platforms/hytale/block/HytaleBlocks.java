package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.ResourceType;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.event.events.ShutdownEvent;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.OpenCustomUIInteraction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.HubPagesApi;
import net.ofatech.controlcore.domain.event.ClaimChanged;
import net.ofatech.sciencecore.api.MaterialsApi;
import net.ofatech.technicalcore.api.BlocksApi;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.machine.ChangeLimit;
import net.ofatech.technicalcore.application.machine.MachineActions;
import net.ofatech.technicalcore.application.machine.PlayerNames;
import net.ofatech.technicalcore.application.machine.Wrench;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.event.EventPublisher;
import net.ofatech.technicalcore.domain.ports.game.Permissions;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.mapping.Messages;

/** Registers our block data and everything that works on it. */
public final class HytaleBlocks {

    /** The name block asset files use for {@link OwnBlock}. Saved worlds contain it, so it never changes. */
    private static final String COMPONENT = "TechnicalCoreBlock";

    private static final int STOP_SECONDS = 10;

    private final JavaPlugin plugin;
    private final AddonLists lists;
    private final MaterialsApi materials;
    private final Permissions permissions;
    private final Log log;
    private final HubPagesApi hubPages;
    private final PlayerNames names;
    private final HytaleItems items = new HytaleItems();
    private final String adminPermission;
    private final Predicate<PlayerId> admins;
    private Overview overview;

    public HytaleBlocks(
            JavaPlugin plugin,
            AddonLists lists,
            MaterialsApi materials,
            HubPagesApi hubPages,
            Permissions permissions,
            PlayerNames names,
            Log log) {
        this.names = names;
        this.hubPages = hubPages;
        this.plugin = plugin;
        this.lists = lists;
        this.materials = materials;
        this.permissions = permissions;
        this.log = log;
        this.adminPermission = plugin.getBasePermission() + ".admin";
        this.admins = id -> permissions.has(id, adminPermission);
    }

    private void openLines(PlayerId id) {
        overview.problems().thenAccept(entries -> {
            PlayerRef player = Universe.get().getPlayer(id.value());
            if (player != null) {
                LinesPage.open(player, overview, entries, admins, log);
            }
        });
    }

    /** @return what other mods can do with placed blocks; it works once {@link #register} was called */
    public BlocksApi api() {
        return new BlockCalls(() -> overview, items, admins, names, log);
    }

    /** @param events hears what happens to our blocks */
    public void register(EventPublisher events) {
        var claimChanges = new AtomicLong();
        var blocks = plugin.getChunkStoreRegistry();
        var limit = new ChangeLimit(System::nanoTime);
        var type = blocks.registerComponent(OwnBlock.class, COMPONENT, OwnBlock.CODEC);
        var worldBlocks =
                blocks.registerResource(WorldBlocks.class, () -> new WorldBlocks(lists, items, events, log, limit));
        blocks.registerSystem(
                new BlockSystems.Presence(type, worldBlocks, lists, items, materials, claimChanges::get, log));
        var claimEvents =
                ControlCoreApi.get().events().subscribe(ClaimChanged.class, event -> claimChanges.incrementAndGet());
        blocks.registerSystem(new BlockSystems.Replaced(type, worldBlocks, log));
        blocks.registerSystem(new BlockSystems.ReplacedStored(type, log));
        blocks.registerSystem(new BlockSystems.Unloading(worldBlocks));
        blocks.registerSystem(new BlockSystems.Ticking(worldBlocks));

        overview = new Overview(worldBlocks, log);
        OwnCommands.all(overview, admins, adminPermission, log)
                .forEach(command -> plugin.getCommandRegistry().registerCommand(command));
        hubPages.register("technicalcore", 0, AdminPages.lines(admins, id -> openLines(id)));
        OpenCustomUIInteraction.registerBlockEntityCustomPage(
                plugin,
                MachinePage.class,
                MachinePage.ID,
                (player, block) -> open(player, block, type, worldBlocks, items, admins));
        OpenCustomUIInteraction.registerBlockEntityCustomPage(
                plugin, PipePage.class, PipePage.ID, (player, block) -> openPipe(player, block, worldBlocks));

        var wrench = new Wrench();
        WrenchInteraction.use(
                (world, player, at, face, action) -> wrench(wrench, world, player, at, face, action, worldBlocks));
        plugin.getCodecRegistry(Interaction.CODEC)
                .register(WrenchInteraction.TYPE, WrenchInteraction.class, WrenchInteraction.CODEC);

        var tankFailures = GuardSystems.tankFailures(log);
        var guard = new GuardSystems.Guard(worldBlocks, permissions, adminPermission, tankFailures);
        var tankChanges = HytaleBlockChanger.guardTanks(ControlCoreApi.get().blockChanges(), worldBlocks, tankFailures);
        var entities = plugin.getEntityStoreRegistry();
        entities.registerSystem(new GuardSystems.Breaking(guard));
        entities.registerSystem(new GuardSystems.Damaging(guard));
        entities.registerSystem(new GuardSystems.DamagingByNobody(guard));
        entities.registerSystem(new GuardSystems.Placing(guard));
        entities.registerSystem(new GuardSystems.Using(guard));

        // Right before Hytale stops the worlds, which is the last moment a change is still saved.
        plugin.getEventRegistry().register((short) (ShutdownEvent.SHUTDOWN_WORLDS - 1), ShutdownEvent.class, event -> {
            claimEvents.close();
            tankChanges.close();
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

    /** On the world's thread. Claims and protection mods are asked on every click, as when a screen is opened. */
    private void wrench(
            Wrench wrench,
            World world,
            PlayerRef player,
            BlockPos clicked,
            Face face,
            Wrench.Action action,
            ResourceType<ChunkStore, WorldBlocks> worldBlocks) {
        Ref<EntityStore> ref = player.getReference();
        var grid = world.getChunkStore();
        var section = BlockContainer.section(grid, clicked);
        if (ref == null || ref.getStore() != world.getEntityStore().getStore() || section == null) {
            return;
        }
        BlockPos at = BlockContainer.mainBlock(clicked, section.getFiller(clicked.x(), clicked.y(), clicked.z()));
        var blocks = grid.getStore().getResource(worldBlocks).grid(grid).blocks();
        // A click on a block that is not ours does nothing.
        if (blocks.readout(at).isEmpty() || (action == Wrench.Action.FACE && face == null)) {
            return;
        }
        if (!UseQuestion.mayUse(grid, at, ref, ref.getStore())) {
            player.sendMessage(
                    Messages.error(Error.forbidden("Machine.NotAllowedThere", "You may not use this block")));
            return;
        }
        var done = wrench.use(
                action,
                MachinePage.visitor(player, ref, ref.getStore(), at, admins),
                new MachineActions<>(blocks, at),
                face);
        if (done.isFailure()) {
            player.sendMessage(Messages.error(done.error()));
        } else {
            done.value().forEach(key -> player.sendMessage(Message.translation(key)));
        }
    }

    /** @return the page, or null if there is nothing to show or the player may not see it */
    private MachinePage open(
            PlayerRef player,
            Ref<ChunkStore> block,
            ComponentType<ChunkStore, OwnBlock> type,
            ResourceType<ChunkStore, WorldBlocks> worldBlocks,
            HytaleItems items,
            Predicate<PlayerId> admins) {
        Store<ChunkStore> store = block.getStore();
        WorldBlocks world = store.getResource(worldBlocks);
        WorldBlocks.Live place = world.find(block);
        Ref<EntityStore> entity = player.getReference();
        if (place == null || place.blockType() == null || place.blockType().getItem() == null || entity == null) {
            return null;
        }
        var container = store.getComponent(block, ItemContainerBlock.getComponentType());
        var subject = new MachinePage.Subject(
                new MachineActions<>(place.grid().blocks(), place.pos()),
                place.pos(),
                place.blockType().getItem(),
                container == null ? null : container.getItemContainer(),
                store.getComponent(block, type).inputs(),
                place.grid().chunks());
        var page = new MachinePage(
                player,
                subject,
                lists,
                materials,
                items,
                admins,
                names,
                ControlCoreApi.get().frequencies(),
                log);
        return watched(page, page.view(entity, entity.getStore()), player, world);
    }

    /** @return the page, or null if there is no pipe or the player may not see it */
    private PipePage openPipe(
            PlayerRef player, Ref<ChunkStore> block, ResourceType<ChunkStore, WorldBlocks> worldBlocks) {
        WorldBlocks world = block.getStore().getResource(worldBlocks);
        WorldBlocks.Live place = world.find(block);
        Ref<EntityStore> entity = player.getReference();
        if (place == null || entity == null) {
            return null;
        }
        WorldBlocks.Grid grid = place.grid();
        var page = new PipePage(
                player,
                new MachineActions<>(grid.blocks(), place.pos()),
                grid.chunks(),
                place.pos(),
                admins,
                names,
                log);
        return watched(page, page.view(entity, entity.getStore()), player, world);
    }

    private static <P extends WorldBlocks.Viewer> P watched(
            P page, Result<Readout> allowed, PlayerRef player, WorldBlocks world) {
        if (allowed.isFailure()) {
            player.sendMessage(Messages.error(allowed.error()));
            return null;
        }
        world.watch(page);
        return page;
    }
}
