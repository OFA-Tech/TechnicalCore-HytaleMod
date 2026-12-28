package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.server.core.inventory.ItemStack;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;
import net.ofatech.technicalcore.api.BlocksApi;
import net.ofatech.technicalcore.application.machine.MachineActions;
import net.ofatech.technicalcore.application.machine.MachineActions.Visitor;
import net.ofatech.technicalcore.application.machine.PlacedBlocks;
import net.ofatech.technicalcore.application.machine.PlayerNames;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.Bucket;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.MachineSettings;
import net.ofatech.technicalcore.domain.machine.Pasted;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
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
record BlockCalls(Worlds worlds, Supplier<List<Bucket>> buckets, PlayerNames names) implements BlocksApi {

    private static final Error STOCK_USE =
            Error.forbidden("Machine.StockNotAllowed", "You may not use this stock sensor here");
    private static final Error BLOCK_USE = Error.forbidden("Machine.NotAllowedThere", "You may not use this block");

    /** Where a call finds its block: the running server, or a test. */
    interface Worlds {
        <T> CompletableFuture<Result<T>> ask(BlockAddress at, Function<Spot, Result<T>> question);
    }

    /** A loaded world, as a call sees it on that world's thread. */
    interface Spot {
        PlacedBlocks<ItemStack> blocks();

        /** @return the player, or null if they are not in this world */
        Caller caller(PlayerId id, BlockPos at);

        Check check(BlockPos main, PlayerId owner, Shape shape);
    }

    /** A player who calls, and what protection mods say to them. */
    interface Caller {
        Visitor visitor();

        BagPurse<ItemStack> purse();

        boolean mayUse(BlockPos pos);
    }

    /** One change by a player who is there. */
    private interface Change<T> {
        Result<T> make(MachineActions<ItemStack> actions, Caller caller);
    }

    @Override
    public CompletableFuture<Result<Readout>> read(BlockAddress at) {
        return worlds.ask(
                at,
                spot -> spot.blocks().readout(at.pos()).map(Result::success).orElseGet(() -> Result.failure(gone())));
    }

    @Override
    public CompletableFuture<Result<Signal>> signal(BlockAddress at) {
        return worlds.ask(at, spot -> Result.success(spot.blocks().signal(at.pos())));
    }

    @Override
    public CompletableFuture<Result<Check>> checkShape(BlockAddress main, PlayerId owner, Shape shape) {
        return worlds.ask(main, spot -> Result.success(spot.check(main.pos(), owner, shape)));
    }

    @Override
    public CompletableFuture<Result<Void>> setFace(PlayerId player, BlockAddress at, Face face, boolean open) {
        return change(player, at, (actions, caller) -> actions.setFace(caller.visitor(), face, open));
    }

    @Override
    public CompletableFuture<Result<Void>> setPrivate(PlayerId player, BlockAddress at, boolean closed) {
        return change(player, at, (actions, caller) -> actions.setPrivate(caller.visitor(), closed));
    }

    @Override
    public CompletableFuture<Result<Void>> trust(PlayerId player, BlockAddress at, PlayerId other) {
        return change(player, at, (actions, caller) -> actions.trust(caller.visitor(), other, names));
    }

    @Override
    public CompletableFuture<Result<Void>> untrust(PlayerId player, BlockAddress at, PlayerId other) {
        return change(player, at, (actions, caller) -> actions.untrust(caller.visitor(), other));
    }

    @Override
    public CompletableFuture<Result<SignalSetting>> signalSetting(BlockAddress at) {
        return own(at, MachineActions::signalSetting);
    }

    @Override
    public CompletableFuture<Result<StockReading>> stockSensor(PlayerId player, BlockAddress at) {
        return change(player, at, STOCK_USE, (actions, caller) -> actions.stockSensor(caller.visitor()));
    }

    @Override
    public CompletableFuture<Result<Void>> setStockThresholds(PlayerId player, BlockAddress at, long low, long high) {
        return change(
                player, at, STOCK_USE, (actions, caller) -> actions.setStockThresholds(caller.visitor(), low, high));
    }

    @Override
    public CompletableFuture<Result<List<SwitchChoice>>> switches(PlayerId player, BlockAddress at) {
        return change(player, at, (actions, caller) -> actions.switches(caller.visitor()));
    }

    @Override
    public CompletableFuture<Result<List<SwitchChoice>>> switches(BlockAddress at) {
        return own(at, MachineActions::ownSwitches);
    }

    @Override
    public CompletableFuture<Result<Void>> setRun(PlayerId player, BlockAddress at, Run run) {
        return change(player, at, (actions, caller) -> actions.setRun(caller.visitor(), run));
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
                (actions, caller) ->
                        switchAt == null ? actions.unlink(caller.visitor()) : actions.link(caller.visitor(), switchAt));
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
                (actions, caller) -> frequency == null
                        ? actions.unlink(caller.visitor())
                        : actions.linkFrequency(caller.visitor(), frequency));
    }

    @Override
    public CompletableFuture<Result<Void>> linkFrequency(BlockAddress at, String frequency) {
        return own(at, actions -> frequency == null ? actions.ownUnlink() : actions.ownLinkFrequency(frequency));
    }

    @Override
    public CompletableFuture<Result<List<SwitchChoice>>> frequencySwitches(PlayerId player, BlockAddress at) {
        return change(player, at, (actions, caller) -> actions.frequencySwitches(caller.visitor()));
    }

    @Override
    public CompletableFuture<Result<List<SwitchChoice>>> frequencySwitches(BlockAddress at) {
        return own(at, MachineActions::ownFrequencySwitches);
    }

    @Override
    public CompletableFuture<Result<Void>> setSwitchFrequency(PlayerId player, BlockAddress at, String frequency) {
        return change(player, at, (actions, caller) -> actions.setFrequency(caller.visitor(), frequency));
    }

    @Override
    public CompletableFuture<Result<Void>> setSwitchFrequency(BlockAddress at, String frequency) {
        return own(at, actions -> actions.ownSetFrequency(frequency));
    }

    private <T> CompletableFuture<Result<T>> own(BlockAddress at, Function<MachineActions<ItemStack>, Result<T>> call) {
        return worlds.ask(at, spot -> call.apply(new MachineActions<>(spot.blocks(), at.pos())));
    }

    @Override
    public CompletableFuture<Result<MachineSettings>> copySettings(PlayerId player, BlockAddress at) {
        return change(player, at, (actions, caller) -> actions.copy(caller.visitor()));
    }

    @Override
    public CompletableFuture<Result<Pasted>> pasteSettings(PlayerId player, BlockAddress at, MachineSettings settings) {
        return change(player, at, (actions, caller) -> actions.paste(caller.visitor(), settings));
    }

    @Override
    public CompletableFuture<Result<Void>> setMode(PlayerId player, BlockAddress at, Readout.Mode mode) {
        return change(player, at, (actions, caller) -> actions.setMode(caller.visitor(), mode));
    }

    @Override
    public CompletableFuture<Result<Void>> press(PlayerId player, BlockAddress at) {
        return change(player, at, BLOCK_USE, (actions, caller) -> actions.press(caller.visitor()));
    }

    @Override
    public CompletableFuture<Result<Void>> resetFuse(PlayerId player, BlockAddress at) {
        return change(player, at, BLOCK_USE, (actions, caller) -> actions.resetFuse(caller.visitor()));
    }

    @Override
    public CompletableFuture<Result<Void>> setPipeFace(PlayerId player, BlockAddress at, Face face, PipeFace setting) {
        return change(
                player,
                at,
                (actions, caller) -> actions.setPipeFace(
                        caller.visitor(),
                        face,
                        setting,
                        asked -> caller.mayUse(at.pos().next(asked))));
    }

    @Override
    public CompletableFuture<Result<Void>> emptyBucket(PlayerId player, BlockAddress at) {
        return change(
                player,
                at,
                BLOCK_USE,
                (actions, caller) -> actions.emptyBucket(caller.visitor(), buckets.get(), caller.purse()));
    }

    @Override
    public CompletableFuture<Result<Void>> fillBucket(PlayerId player, BlockAddress at) {
        return change(
                player,
                at,
                BLOCK_USE,
                (actions, caller) -> actions.fillBucket(caller.visitor(), buckets.get(), caller.purse()));
    }

    @Override
    public CompletableFuture<Result<Void>> addUpgrade(PlayerId player, BlockAddress at, String item) {
        return change(player, at, (actions, caller) -> actions.addUpgrade(caller.visitor(), item, caller.purse()));
    }

    @Override
    public CompletableFuture<Result<Void>> removeUpgrade(PlayerId player, BlockAddress at, int index) {
        return change(player, at, (actions, caller) -> actions.removeUpgrade(caller.visitor(), index, caller.purse()));
    }

    @Override
    public CompletableFuture<Result<Void>> raiseTier(PlayerId player, BlockAddress at, int from) {
        return change(player, at, (actions, caller) -> actions.raiseTier(caller.visitor(), from, caller.purse()));
    }

    private <T> CompletableFuture<Result<T>> change(PlayerId id, BlockAddress at, Change<T> change) {
        return change(id, at, null, change);
    }

    private <T> CompletableFuture<Result<T>> change(PlayerId id, BlockAddress at, Error ifNoUse, Change<T> change) {
        return worlds.ask(at, spot -> {
            Caller caller = spot.caller(id, at.pos());
            if (caller == null) {
                return Result.failure(Error.forbidden("Machine.TooFar", "You are too far away"));
            }
            if (ifNoUse != null && !caller.mayUse(at.pos())) {
                return Result.failure(ifNoUse);
            }
            return change.make(new MachineActions<>(spot.blocks(), at.pos()), caller);
        });
    }

    static Error gone() {
        return Error.notFound("Machine.Gone", "This machine is no longer there");
    }
}
