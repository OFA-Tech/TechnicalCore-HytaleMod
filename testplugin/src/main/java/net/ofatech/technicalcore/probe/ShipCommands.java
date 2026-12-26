package net.ofatech.technicalcore.probe;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.system.tick.TickingSystem;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractWorldCommand;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.nameplate.Nameplate;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.chunkgrid.ChunkGridAttachment;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGridBounds;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import java.util.UUID;
import javax.annotation.Nonnull;
import org.joml.Vector3d;

/** TC-195, test T1: one 1x1x1 grid tied to an entity. Nothing of it is saved. */
final class ShipCommands extends AbstractCommandCollection {

    private static final HytaleLogger LOG = HytaleLogger.forEnclosingClass();
    private static final int DISTANCE = 10;

    // One ship at a time on the whole server; a restart forgets it, as it forgets the grid.
    private static volatile Ref<EntityStore> ship;
    private static double eastLeft;

    ShipCommands() {
        super("ship", "A throwaway moving block grid (TC-195)");
        addSubCommand(new Make());
        addSubCommand(new Move());
        addSubCommand(new Remove());
    }

    static boolean confirmed(String word) {
        return "throwaway".equals(word);
    }

    private static void say(CommandContext context, String line) {
        LOG.atInfo().log(line);
        context.sendMessage(Message.raw(line));
    }

    private static final class Make extends AbstractPlayerCommand {
        private final RequiredArg<String> word =
                withRequiredArg("word", "Type throwaway: this world may be destroyed", ArgTypes.STRING);

        Make() {
            super("make", "Make the ship 10 blocks in front of you");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context,
                @Nonnull Store<EntityStore> store,
                @Nonnull Ref<EntityStore> ref,
                @Nonnull PlayerRef player,
                @Nonnull World world) {
            if (!confirmed(context.get(word))) {
                say(context, "No ship made. Use a world that may be destroyed and type: tcprobe ship make throwaway");
                return;
            }
            if (ship != null && ship.isValid()) {
                say(context, "There is a ship already; remove it first");
                return;
            }
            var yaw = store.getComponent(ref, HeadRotation.getComponentType())
                    .getRotation()
                    .yaw();
            var at = new Vector3d(store.getComponent(ref, TransformComponent.getComponentType())
                            .getPosition())
                    .add(Transform.getDirection(0, yaw).mul(DISTANCE));

            var gridHolder = ChunkStore.REGISTRY.newHolder();
            var grid = new ChunkGrid(world, new ChunkGridBounds(1, 1, 1));
            gridHolder.addComponent(ChunkGrid.getComponentType(), grid);
            var gridRef = world.getChunkStore().getStore().addEntity(gridHolder, AddReason.SPAWN);
            grid.setLoader(new ShipLoader(line -> LOG.atInfo().log(line), new ShipDeck()));

            var holder = EntityStore.REGISTRY.newHolder();
            var transform = new TransformComponent();
            transform.setPosition(at);
            holder.addComponent(TransformComponent.getComponentType(), transform);
            holder.addComponent(UUIDComponent.getComponentType(), new UUIDComponent(UUID.randomUUID()));
            holder.addComponent(NetworkId.getComponentType(), new NetworkId(store.getExternalData().takeNextNetworkId()));
            // A name above the pivot shows that the entity is seen and moves, even if the blocks are not drawn.
            holder.addComponent(Nameplate.getComponentType(), new Nameplate("TCProbe ship"));
            holder.ensureComponent(EntityModule.get().getVisibleComponentType());
            holder.ensureComponent(EntityStore.REGISTRY.getNonSerializedComponentType());
            @SuppressWarnings("removal") // the only way the server offers to tie a grid to an entity
            var attachment = ChunkGridAttachment.dev_createChunkGridAttachment(
                    gridRef, new Vector3d(ShipDeck.SIZE / 2.0, 0, ShipDeck.SIZE / 2.0));
            holder.addComponent(ChunkGridAttachment.getComponentType(), attachment);
            ship = store.addEntity(holder, AddReason.SPAWN);
            eastLeft = 0;
            say(context, "Ship made at " + Math.round(at.x) + " " + Math.round(at.y) + " " + Math.round(at.z));
        }
    }

    private static final class Move extends AbstractWorldCommand {
        private final RequiredArg<Integer> blocks =
                withRequiredArg("blocks", "How many blocks east, one a second", ArgTypes.INTEGER);

        Move() {
            super("move", "Move the ship east");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context, @Nonnull World world, @Nonnull Store<EntityStore> store) {
            if (ship == null || !ship.isValid() || ship.getStore() != store) {
                say(context, "No ship in this world");
                return;
            }
            eastLeft = context.get(blocks);
            say(context, "Moving the ship " + context.get(blocks) + " blocks east");
        }
    }

    private static final class Remove extends AbstractWorldCommand {
        Remove() {
            super("remove", "Remove the ship");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context, @Nonnull World world, @Nonnull Store<EntityStore> store) {
            if (ship == null || !ship.isValid() || ship.getStore() != store) {
                say(context, "No ship in this world");
                return;
            }
            store.removeEntity(ship, RemoveReason.REMOVE);
            ship = null;
            say(context, "Ship removed");
        }
    }

    static final class Sailing extends TickingSystem<EntityStore> {
        @Override
        public void tick(float dt, int systemIndex, @Nonnull Store<EntityStore> store) {
            var moving = ship;
            if (moving == null) {
                return;
            }
            if (!moving.isValid()) {
                LOG.atInfo().log("The ship's entity is gone without a remove command");
                ship = null;
                return;
            }
            if (moving.getStore() != store) {
                return;
            }
            var at = store.getComponent(moving, TransformComponent.getComponentType())
                    .getPosition();
            if (eastLeft != 0) {
                double step = Math.clamp(eastLeft, -dt, dt);
                eastLeft -= step;
                at.add(step, 0, 0);
            }
            var world = store.getExternalData().getWorld();
            var here = new Vector3d(at);
            // Not inside this tick: waking a section adds its entities back to the store being ticked.
            world.execute(() -> {
                keepTicking(world, here.x, here.y, here.z);
                keepTicking(world, here.x + 1, here.y, here.z);
            });
        }

        /**
         * A world section that stops ticking takes its entities out of the world, and an unsaved one does not come
         * back: the ship would be gone as soon as nobody stands near it.
         */
        private static void keepTicking(World world, double x, double y, double z) {
            var chunks = world.getChunkStore().getStore().getExternalData();
            chunks.getChunkSectionReferenceAsync(
                            ChunkUtil.chunkCoordinate(x),
                            ChunkUtil.chunkCoordinate(y),
                            ChunkUtil.chunkCoordinate(z),
                            GetChunkFlags.SET_TICKING)
                    .thenAcceptAsync(
                            section -> {
                                if (section != null && section.isValid()) {
                                    var held = section.getStore().getComponent(section, ChunkSection.getComponentType());
                                    held.resetKeepAlive();
                                    held.resetActiveTimer();
                                }
                            },
                            world);
        }
    }
}
