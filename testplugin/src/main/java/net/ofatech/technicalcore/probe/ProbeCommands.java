package net.ofatech.technicalcore.probe;

import com.hypixel.hytale.builtin.crafting.CraftingPlugin;
import com.hypixel.hytale.builtin.crafting.component.CraftingManager;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.BenchType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractWorldCommand;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.windows.ContainerWindow;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.SimpleItemContainer;
import com.hypixel.hytale.server.core.inventory.container.filter.FilterActionType;
import com.hypixel.hytale.server.core.inventory.container.filter.SlotFilter;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.commands.block.SimpleBlockCommand;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import java.util.Optional;
import javax.annotation.Nonnull;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.block.HytaleSurroundings;
import org.joml.Vector3i;

final class ProbeCommands extends AbstractCommandCollection {

    ProbeCommands() {
        super("tcprobe", "TechnicalCore design checks");
        requirePermission("technicalcore.probe");
        addSubCommand(new ReadBlock());
        addSubCommand(new WriteBlock());
        addSubCommand(new UnloadMode());
        addSubCommand(new ChargedItem());
        addSubCommand(new HeldItem());
        addSubCommand(new Slots());
        addSubCommand(new Recipes());
        addSubCommand(new Screen());
        addSubCommand(new PlaceEvent());
        addSubCommand(new Cost());
        addSubCommand(new Fill());
        addSubCommand(new Around());
        addSubCommand(new ShipCommands());
        addSubCommand(new WaterCommands());
        addSubCommand(new LookProbe.Toggle());
        addSubCommand(new LookProbe.Label());
    }

    private static ProbeBlock find(CommandContext context, ChunkStore chunks, Ref<ChunkStore> section, int x, int y, int z) {
        var ref = BlockModule.getBlockEntity(chunks.getStore(), section, x, y, z);
        var probe = ref == null ? null : chunks.getStore().getComponent(ref, ProbeBlock.type);
        if (probe == null) {
            context.sendMessage(Message.raw("No probe data at " + x + " " + y + " " + z));
        }
        return probe;
    }

    /** Checks 1, 2, 3 and 8. */
    private static final class ReadBlock extends SimpleBlockCommand {
        ReadBlock() {
            super("read", "Show the saved data of a block");
        }

        @Override
        protected void executeWithBlock(
                @Nonnull CommandContext context,
                @Nonnull ChunkStore chunks,
                @Nonnull Ref<ChunkStore> section,
                int x,
                int y,
                int z) {
            var probe = find(context, chunks, section, x, y, z);
            if (probe != null) {
                context.sendMessage(Message.raw(probe.toString()));
            }
        }
    }

    private static final class WriteBlock extends SimpleBlockCommand {
        private final RequiredArg<Integer> energy = withRequiredArg("energy", "Energy in J", ArgTypes.INTEGER);
        private final RequiredArg<Integer> burn = withRequiredArg("burn", "Burn time left in ms", ArgTypes.INTEGER);

        WriteBlock() {
            super("write", "Set the saved data of a block");
        }

        @Override
        protected void executeWithBlock(
                @Nonnull CommandContext context,
                @Nonnull ChunkStore chunks,
                @Nonnull Ref<ChunkStore> section,
                int x,
                int y,
                int z) {
            var probe = find(context, chunks, section, x, y, z);
            if (probe == null) {
                return;
            }
            probe.energy = context.get(energy);
            probe.burnMillis = context.get(burn);
            var ref = BlockModule.getBlockEntity(chunks.getStore(), section, x, y, z);
            chunks.getStore()
                    .getComponent(ref, BlockModule.BlockStateInfo.getComponentType())
                    .markNeedsSaving();
            context.sendMessage(Message.raw("Wrote " + probe));
        }
    }

    /** Check 2. */
    private static final class UnloadMode extends AbstractWorldCommand {
        private final RequiredArg<Boolean> cancel =
                withRequiredArg("cancel", "Cancel one unload so the write can be saved", ArgTypes.BOOLEAN);

        UnloadMode() {
            super("unloadmode", "Choose how the write during unloading is done");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context, @Nonnull World world, @Nonnull Store<EntityStore> store) {
            ProbeSystems.Unloading.cancelUnload = context.get(cancel);
            context.sendMessage(Message.raw("Cancel one unload: " + ProbeSystems.Unloading.cancelUnload));
        }
    }

    /** Check 8: a battery with 5,000 J and a generator with 42 seconds of burn time, as items. */
    private static final class ChargedItem extends AbstractPlayerCommand {
        ChargedItem() {
            super("items", "Give a charged battery and a half-burnt generator");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context,
                @Nonnull Store<EntityStore> store,
                @Nonnull Ref<EntityStore> ref,
                @Nonnull PlayerRef player,
                @Nonnull World world) {
            var inventory = InventoryComponent.getCombined(store, ref, InventoryComponent.HOTBAR_FIRST);
            inventory.addItemStack(item("TCProbe_Battery", 5000, 0));
            inventory.addItemStack(item("TCProbe_Generator", 0, 42000));
        }

        private static ItemStack item(String id, long energy, long burnMillis) {
            var probe = new ProbeBlock();
            probe.energy = energy;
            probe.burnMillis = burnMillis;
            var holder = ChunkStore.REGISTRY.newHolder();
            holder.addComponent(ProbeBlock.type, probe);
            return new ItemStack(id).withMetadata(ItemStack.Metadata.BLOCK_HOLDER, ChunkStore.REGISTRY.serialize(holder));
        }
    }

    private static final class HeldItem extends AbstractPlayerCommand {
        HeldItem() {
            super("held", "Show the data on the held item");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context,
                @Nonnull Store<EntityStore> store,
                @Nonnull Ref<EntityStore> ref,
                @Nonnull PlayerRef player,
                @Nonnull World world) {
            var held = InventoryComponent.getItemInHand(store, ref);
            context.sendMessage(Message.raw(held == null ? "Empty hand" : held.getItemId() + " " + held.getMetadata()));
        }
    }

    /** Check 6: slot 0 takes items, slot 1 is output only and starts with one item to take out. */
    private static final class Slots extends AbstractPlayerCommand {
        Slots() {
            super("slots", "Open a container whose second slot is output only");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context,
                @Nonnull Store<EntityStore> store,
                @Nonnull Ref<EntityStore> ref,
                @Nonnull PlayerRef player,
                @Nonnull World world) {
            var container = new SimpleItemContainer((short) 2);
            container.setItemStackForSlot((short) 1, new ItemStack("TCProbe_Battery"));
            container.setSlotFilter(FilterActionType.ADD, (short) 1, SlotFilter.DENY);
            store.getComponent(ref, Player.getComponentType())
                    .getWindowManager()
                    .openWindow(ref, new ContainerWindow(container), store);
        }
    }

    /** Check 9: what our machine would make, to compare with the furnace. */
    private static final class Recipes extends AbstractWorldCommand {
        Recipes() {
            super("recipes", "List the furnace recipes as our machine reads them");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context, @Nonnull World world, @Nonnull Store<EntityStore> store) {
            var recipes = CraftingPlugin.getBenchRecipes(BenchType.Processing, "Furnace");
            context.sendMessage(Message.raw(recipes.size() + " furnace recipes"));
            for (var recipe : recipes) {
                context.sendMessage(Message.raw(recipe.getId() + ": " + CraftingManager.getInputMaterials(recipe) + " -> "
                        + CraftingManager.getOutputItemStacks(recipe) + " in " + recipe.getTimeSeconds() + " s"));
            }
        }
    }

    /** Check 5. */
    private static final class Screen extends AbstractPlayerCommand {
        Screen() {
            super("screen", "Open a custom screen with item slots");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context,
                @Nonnull Store<EntityStore> store,
                @Nonnull Ref<EntityStore> ref,
                @Nonnull PlayerRef player,
                @Nonnull World world) {
            store.getComponent(ref, Player.getComponentType())
                    .getPageManager()
                    .openCustomPage(ref, store, new ProbePage(player));
        }
    }

    /** Check 7: asks permission to place at y=0, once with our listener cancelling and once without. */
    private static final class PlaceEvent extends AbstractPlayerCommand {
        PlaceEvent() {
            super("placeevent", "Send a PlaceBlockEvent and show whether it came back cancelled");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context,
                @Nonnull Store<EntityStore> store,
                @Nonnull Ref<EntityStore> ref,
                @Nonnull PlayerRef player,
                @Nonnull World world) {
            for (boolean deny : new boolean[] {true, false}) {
                var event = new PlaceBlockEvent(
                        world.getChunkStore(), new ItemStack("TCProbe_Cable"), new Vector3i(0, 0, 0), RotationTuple.get(0));
                ProbeSystems.DenyPlace.deny = deny;
                try {
                    store.invoke(ref, event);
                } finally {
                    ProbeSystems.DenyPlace.deny = false;
                }
                context.sendMessage(Message.raw("Listener cancels: " + deny + ", we see cancelled: " + event.isCancelled()));
            }
        }
    }

    /** Row 26 of docs/in-game-checks.md: sun, sky and liquids as the real adapter reads them. */
    private static final class Around extends SimpleBlockCommand {
        Around() {
            super("around", "Show daylight, free sky and the liquids beside a position");
        }

        @Override
        protected void executeWithBlock(
                @Nonnull CommandContext context,
                @Nonnull ChunkStore chunks,
                @Nonnull Ref<ChunkStore> section,
                int x,
                int y,
                int z) {
            var around = new HytaleSurroundings(chunks, new BlockPos(x, y, z), fluid -> Optional.of(fluid));
            context.sendMessage(Message.raw("daylight=" + around.daylight() + " openSky=" + around.openSky()));
            for (Face face : Face.values()) {
                around.liquid(face).ifPresent(liquid -> context.sendMessage(Message.raw(face + ": " + liquid)));
            }
        }
    }

    /** Check 10. */
    private static final class Cost extends AbstractWorldCommand {
        private final RequiredArg<Boolean> on = withRequiredArg("on", "Start or stop measuring", ArgTypes.BOOLEAN);

        Cost() {
            super("cost", "Measure the cost per tick and write it to the server log");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context, @Nonnull World world, @Nonnull Store<EntityStore> store) {
            ProbeCost.running = context.get(on);
            context.sendMessage(Message.raw("Measuring: " + ProbeCost.running));
        }
    }

    /** Check 10: fills the bottom of the 32x32x32 area around a position, so use an empty one. */
    private static final class Fill extends SimpleBlockCommand {
        Fill() {
            super("fill", "Place 1000 cables and 100 machines in the area of this position");
        }

        @Override
        protected void executeWithBlock(
                @Nonnull CommandContext context,
                @Nonnull ChunkStore chunks,
                @Nonnull Ref<ChunkStore> section,
                int x,
                int y,
                int z) {
            for (int i = 0; i < 1100; i++) {
                var block = BlockType.getAssetMap().getAsset(i < 1000 ? "TCProbe_Cable" : "TCProbe_Machine");
                BlockOperations.setBlock(
                        chunks,
                        section,
                        (x & ~31) + i % 32,
                        (y & ~31) + i / 1024,
                        (z & ~31) + i / 32 % 32,
                        BlockType.getAssetMap().getIndex(block.getId()),
                        block,
                        RotationTuple.NONE_INDEX,
                        FillerBlockUtil.NO_FILLER,
                        SetBlockSettings.NONE);
            }
            context.sendMessage(Message.raw("Placed 1000 cables and 100 machines"));
        }
    }
}