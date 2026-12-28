package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.ofatech.technicalcore.api.BlocksApi;
import net.ofatech.technicalcore.application.machine.MachineActions;
import net.ofatech.technicalcore.application.machine.MachineActions.Visitor;
import net.ofatech.technicalcore.application.machine.PlacedBlocks;
import net.ofatech.technicalcore.application.machine.PlayerNames;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.MachineSettings;
import net.ofatech.technicalcore.domain.machine.Pasted;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.signal.Run;
import net.ofatech.technicalcore.domain.signal.Signal;
import net.ofatech.technicalcore.domain.signal.SignalSetting;
import net.ofatech.technicalcore.domain.signal.StockReading;
import net.ofatech.technicalcore.domain.signal.SwitchChoice;
import net.ofatech.technicalcore.domain.structure.Check;
import net.ofatech.technicalcore.domain.structure.Shape;

/** Other mods' calls. They take the same path as a click on the screen: {@link MachineActions}. */
record BlockCalls(Supplier<Overview> worlds, HytaleItems items, Predicate<PlayerId> admins, PlayerNames names, Log log)
        implements BlocksApi {

    private static final AtomicBoolean CLAIMS_FAILED = new AtomicBoolean();

    private static final Error STOCK_USE =
            Error.forbidden("Machine.StockNotAllowed", "You may not use this stock sensor here");
    private static final Error BLOCK_USE = Error.forbidden("Machine.NotAllowedThere", "You may not use this block");

    /** One change by a player who is there and may open the block's screen. */
    private interface Change<T> {
        Result<T> make(MachineActions<ItemStack> actions, Visitor visitor, HytalePurse purse);
    }

    @Override
    public CompletableFuture<Result<Readout>> read(BlockAddress at) {
        return ask(
                at,
                world -> blocks ->
                        blocks.readout(at.pos()).map(Result::success).orElseGet(() -> Result.failure(gone())));
    }

    @Override
    public CompletableFuture<Result<Signal>> signal(BlockAddress at) {
        return ask(at, world -> blocks -> Result.success(blocks.signal(at.pos())));
    }

    @Override
    public CompletableFuture<Result<Check>> checkShape(BlockAddress main, PlayerId owner, Shape shape) {
        BlockPos at = main.pos();
        return ask(main, world -> blocks -> {
            var grid = world.getChunkStore();
            var section = BlockContainer.section(grid, at);
            if (section == null) {
                return Result.success(new Check(Check.State.CANNOT_TELL, Set.of(), List.of(), List.of(at)));
            }
            return Result.success(blocks.check(
                    shape,
                    at,
                    BlockSystems.facing(section.getRotation(at.x(), at.y(), at.z())),
                    owner,
                    new HytaleGround(grid, () -> 0, log, CLAIMS_FAILED)));
        });
    }

    @Override
    public CompletableFuture<Result<Void>> setFace(PlayerId player, BlockAddress at, Face face, boolean open) {
        return change(player, at, (actions, visitor, purse) -> actions.setFace(visitor, face, open));
    }

    @Override
    public CompletableFuture<Result<Void>> setPrivate(PlayerId player, BlockAddress at, boolean closed) {
        return change(player, at, (actions, visitor, purse) -> actions.setPrivate(visitor, closed));
    }

    @Override
    public CompletableFuture<Result<Void>> trust(PlayerId player, BlockAddress at, PlayerId other) {
        return change(player, at, (actions, visitor, purse) -> actions.trust(visitor, other, names));
    }

    @Override
    public CompletableFuture<Result<Void>> untrust(PlayerId player, BlockAddress at, PlayerId other) {
        return change(player, at, (actions, visitor, purse) -> actions.untrust(visitor, other));
    }

    @Override
    public CompletableFuture<Result<SignalSetting>> signalSetting(BlockAddress at) {
        return own(at, MachineActions::signalSetting);
    }

    @Override
    public CompletableFuture<Result<StockReading>> stockSensor(PlayerId player, BlockAddress at) {
        return change(player, at, STOCK_USE, (actions, visitor, purse) -> actions.stockSensor(visitor));
    }

    @Override
    public CompletableFuture<Result<Void>> setStockThresholds(PlayerId player, BlockAddress at, long low, long high) {
        return change(
                player, at, STOCK_USE, (actions, visitor, purse) -> actions.setStockThresholds(visitor, low, high));
    }

    @Override
    public CompletableFuture<Result<List<SwitchChoice>>> switches(PlayerId player, BlockAddress at) {
        return change(player, at, (actions, visitor, purse) -> actions.switches(visitor));
    }

    @Override
    public CompletableFuture<Result<List<SwitchChoice>>> switches(BlockAddress at) {
        return own(at, MachineActions::ownSwitches);
    }

    @Override
    public CompletableFuture<Result<Void>> setRun(PlayerId player, BlockAddress at, Run run) {
        return change(player, at, (actions, visitor, purse) -> actions.setRun(visitor, run));
    }

    @Override
    public CompletableFuture<Result<Void>> setRun(BlockAddress at, Run run) {
        return own(at, actions -> actions.ownSetRun(run));
    }

    @Override
    public CompletableFuture<Result<Void>> setSwitch(PlayerId player, BlockAddress at, BlockPos switchAt) {
        return change(
                player,
                at,
                (actions, visitor, purse) ->
                        switchAt == null ? actions.unlink(visitor) : actions.link(visitor, switchAt));
    }

    @Override
    public CompletableFuture<Result<Void>> setSwitch(BlockAddress at, BlockPos switchAt) {
        return own(at, actions -> switchAt == null ? actions.ownUnlink() : actions.ownLink(switchAt));
    }

    @Override
    public CompletableFuture<Result<Void>> linkFrequency(PlayerId player, BlockAddress at, String frequency) {
        return change(
                player,
                at,
                (actions, visitor, purse) ->
                        frequency == null ? actions.unlink(visitor) : actions.linkFrequency(visitor, frequency));
    }

    @Override
    public CompletableFuture<Result<Void>> linkFrequency(BlockAddress at, String frequency) {
        return own(at, actions -> frequency == null ? actions.ownUnlink() : actions.ownLinkFrequency(frequency));
    }

    @Override
    public CompletableFuture<Result<List<SwitchChoice>>> frequencySwitches(PlayerId player, BlockAddress at) {
        return change(player, at, (actions, visitor, purse) -> actions.frequencySwitches(visitor));
    }

    @Override
    public CompletableFuture<Result<List<SwitchChoice>>> frequencySwitches(BlockAddress at) {
        return own(at, MachineActions::ownFrequencySwitches);
    }

    @Override
    public CompletableFuture<Result<Void>> setSwitchFrequency(PlayerId player, BlockAddress at, String frequency) {
        return change(player, at, (actions, visitor, purse) -> actions.setFrequency(visitor, frequency));
    }

    @Override
    public CompletableFuture<Result<Void>> setSwitchFrequency(BlockAddress at, String frequency) {
        return own(at, actions -> actions.ownSetFrequency(frequency));
    }

    private <T> CompletableFuture<Result<T>> own(BlockAddress at, Function<MachineActions<ItemStack>, Result<T>> call) {
        return ask(at, world -> blocks -> call.apply(new MachineActions<>(blocks, at.pos())));
    }

    @Override
    public CompletableFuture<Result<MachineSettings>> copySettings(PlayerId player, BlockAddress at) {
        return change(player, at, (actions, visitor, purse) -> actions.copy(visitor));
    }

    @Override
    public CompletableFuture<Result<Pasted>> pasteSettings(PlayerId player, BlockAddress at, MachineSettings settings) {
        return change(player, at, (actions, visitor, purse) -> actions.paste(visitor, settings));
    }

    @Override
    public CompletableFuture<Result<Void>> setMode(PlayerId player, BlockAddress at, Readout.Mode mode) {
        return change(player, at, (actions, visitor, purse) -> actions.setMode(visitor, mode));
    }

    @Override
    public CompletableFuture<Result<Void>> press(PlayerId player, BlockAddress at) {
        return change(player, at, (actions, visitor, purse) -> actions.press(visitor));
    }

    @Override
    public CompletableFuture<Result<Void>> setPipeFace(PlayerId player, BlockAddress at, Face face, PipeFace setting) {
        return change(player, at, (actions, visitor, purse) -> {
            // The same grid as in ask().
            var grid = purse.store().getExternalData().getWorld().getChunkStore();
            return actions.setPipeFace(
                    visitor,
                    face,
                    setting,
                    asked -> UseQuestion.mayUse(grid, at.pos().next(asked), purse.player(), purse.store()));
        });
    }

    @Override
    public CompletableFuture<Result<Void>> emptyBucket(PlayerId player, BlockAddress at) {
        return change(
                player, at, BLOCK_USE, (actions, visitor, purse) -> actions.emptyBucket(visitor, Buckets.all(), purse));
    }

    @Override
    public CompletableFuture<Result<Void>> fillBucket(PlayerId player, BlockAddress at) {
        return change(
                player, at, BLOCK_USE, (actions, visitor, purse) -> actions.fillBucket(visitor, Buckets.all(), purse));
    }

    @Override
    public CompletableFuture<Result<Void>> addUpgrade(PlayerId player, BlockAddress at, String item) {
        return change(player, at, (actions, visitor, purse) -> actions.addUpgrade(visitor, item, purse));
    }

    @Override
    public CompletableFuture<Result<Void>> removeUpgrade(PlayerId player, BlockAddress at, int index) {
        return change(player, at, (actions, visitor, purse) -> actions.removeUpgrade(visitor, index, purse));
    }

    @Override
    public CompletableFuture<Result<Void>> raiseTier(PlayerId player, BlockAddress at, int from) {
        return change(player, at, (actions, visitor, purse) -> actions.raiseTier(visitor, from, purse));
    }

    private <T> CompletableFuture<Result<T>> change(PlayerId id, BlockAddress at, Change<T> change) {
        return change(id, at, BLOCK_USE, change);
    }

    private <T> CompletableFuture<Result<T>> change(PlayerId id, BlockAddress at, Error ifNoUse, Change<T> change) {
        return ask(at, world -> blocks -> {
            PlayerRef player = Universe.get().getPlayer(id.value());
            Ref<EntityStore> ref = player == null ? null : player.getReference();
            Store<EntityStore> store = world.getEntityStore().getStore();
            // A player in another world belongs to another thread, so nothing of theirs is read here.
            if (ref == null || ref.getStore() != store) {
                return Result.failure(Error.forbidden("Machine.TooFar", "You are too far away"));
            }
            if (!UseQuestion.mayUse(world.getChunkStore(), at.pos(), ref, store)) {
                return Result.failure(ifNoUse);
            }
            return change.make(
                    new MachineActions<>(blocks, at.pos()),
                    MachinePage.visitor(player, ref, store, at.pos(), admins),
                    new HytalePurse(store, ref, items));
        });
    }

    private <T> CompletableFuture<Result<T>> ask(
            BlockAddress at, Function<World, Function<PlacedBlocks<ItemStack>, Result<T>>> question) {
        World world = Universe.get().getWorld(at.world());
        // Reach is measured in the world, so a block on something that moves cannot be checked yet.
        if (world == null || !at.grid().isEmpty()) {
            return CompletableFuture.completedFuture(Result.failure(gone()));
        }
        Result<T> noAnswer = Result.failure(Error.unavailable("Machine.NoAnswer", "The world did not answer in time"));
        // The world's own chunk store is its main grid.
        return worlds.get()
                .ask(
                        world,
                        noAnswer,
                        blocks -> question.apply(world)
                                .apply(blocks.grid(world.getChunkStore()).blocks()));
    }

    private static Error gone() {
        return Error.notFound("Machine.Gone", "This machine is no longer there");
    }
}
