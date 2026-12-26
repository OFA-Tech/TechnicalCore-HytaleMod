package net.ofatech.technicalcore.probe;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractWorldCommand;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;
import org.joml.Vector3d;
import org.joml.Vector3i;

/** TC-200, test T6: one water source set by code, and taken away again. */
final class WaterCommands extends AbstractCommandCollection {

    private static final String WATER = "Water_Source";
    private static final int DISTANCE = 5;

    // One at a time; a restart forgets it, while the water stays in the saved world.
    private static volatile Placed placed;

    private record Placed(String world, Vector3i at) {}

    WaterCommands() {
        super("water", "Water set by code (TC-200)");
        addSubCommand(new Place());
        addSubCommand(new Remove());
    }

    static boolean isAir(int block, int fluid) {
        return block == 0 && fluid == 0;
    }

    static boolean isOurs(int there, int ours) {
        return there == ours;
    }

    static Vector3i ahead(Vector3d feet, float yaw) {
        var spot = Transform.getDirection(0, yaw).mul(DISTANCE).add(feet);
        return new Vector3i((int) Math.floor(spot.x), (int) Math.floor(spot.y), (int) Math.floor(spot.z));
    }

    /** The parts of a loaded world section, or null. */
    record Cell(FluidSection fluids, BlockSection blocks, ChunkSection chunk) {
        static Cell at(World world, Vector3i at) {
            var ref = world.getChunkStore().getChunkSectionReferenceAtBlock(at.x, at.y, at.z);
            if (ref == null || !ref.isValid()) {
                return null;
            }
            Store<ChunkStore> store = world.getChunkStore().getStore();
            var fluids = store.getComponent(ref, FluidSection.getComponentType());
            var blocks = store.getComponent(ref, BlockSection.getComponentType());
            var chunk = store.getComponent(ref, ChunkSection.getComponentType());
            return fluids == null || blocks == null || chunk == null ? null : new Cell(fluids, blocks, chunk);
        }

        void set(World world, Vector3i at, int fluid, int level) {
            fluids.setFluid(at.x, at.y, at.z, fluid, (byte) level);
            BlockOperations.updateBlockArea(world.getChunkStore(), chunk, blocks, at.x, at.y, at.z);
        }
    }

    private static String where(Vector3i at) {
        return at.x + " " + at.y + " " + at.z;
    }

    private static final class Place extends AbstractPlayerCommand {
        private final RequiredArg<String> word =
                withRequiredArg("word", "Type throwaway: this writes to the world", ArgTypes.STRING);

        Place() {
            super("place", "Put one water source 5 blocks ahead, into air only");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context,
                @Nonnull Store<EntityStore> store,
                @Nonnull Ref<EntityStore> ref,
                @Nonnull PlayerRef player,
                @Nonnull World world) {
            if (!ShipCommands.confirmed(context.get(word))) {
                ShipCommands.say(context, "No water placed. It ignores claims; type: tcprobe water place throwaway");
                return;
            }
            if (placed != null) {
                ShipCommands.say(context, "There is probe water at " + where(placed.at()) + " already; remove it first");
                return;
            }
            var at = ahead(
                    store.getComponent(ref, TransformComponent.getComponentType())
                            .getPosition(),
                    store.getComponent(ref, HeadRotation.getComponentType())
                            .getRotation()
                            .yaw());
            var cell = Cell.at(world, at);
            var water = Fluid.getAssetMap().getAsset(WATER);
            if (cell == null || water == null) {
                ShipCommands.say(context, "No water placed: the area or the fluid " + WATER + " is not there");
                return;
            }
            if (!isAir(cell.blocks().get(at.x, at.y, at.z), cell.fluids().getFluidId(at.x, at.y, at.z))) {
                ShipCommands.say(context, "No water placed: " + where(at) + " is not air");
                return;
            }
            cell.set(world, at, Fluid.getAssetMap().getIndex(WATER), water.getMaxFluidLevel());
            placed = new Placed(world.getName(), at);
            ShipCommands.say(context, "Water placed at " + where(at));
        }
    }

    private static final class Remove extends AbstractWorldCommand {
        Remove() {
            super("remove", "Take away the water source the probe placed");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context, @Nonnull World world, @Nonnull Store<EntityStore> store) {
            var mine = placed;
            if (mine == null || !mine.world().equals(world.getName())) {
                ShipCommands.say(context, "No probe water in this world");
                return;
            }
            var at = mine.at();
            var cell = Cell.at(world, at);
            if (cell == null) {
                ShipCommands.say(context, "The area at " + where(at) + " is not loaded; go there and try again");
                return;
            }
            placed = null;
            if (!isOurs(
                    cell.fluids().getFluidId(at.x, at.y, at.z), Fluid.getAssetMap().getIndex(WATER))) {
                ShipCommands.say(context, "Nothing removed: the probe's water is no longer at " + where(at));
                return;
            }
            cell.set(world, at, Fluid.EMPTY_ID, 0);
            ShipCommands.say(context, "Removed the source at " + where(at) + ". Water that flowed on may stay");
        }
    }
}
