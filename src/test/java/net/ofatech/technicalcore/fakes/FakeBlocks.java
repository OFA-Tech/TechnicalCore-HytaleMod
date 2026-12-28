package net.ofatech.technicalcore.fakes;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.ofatech.technicalcore.api.BlocksApi;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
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

/** A server without any of our blocks. */
public final class FakeBlocks implements BlocksApi {

    @Override
    public CompletableFuture<Result<Readout>> read(BlockAddress at) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Signal>> signal(BlockAddress at) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Check>> checkShape(BlockAddress main, PlayerId owner, Shape shape) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> setFace(PlayerId player, BlockAddress at, Face face, boolean open) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<MachineSettings>> copySettings(PlayerId player, BlockAddress at) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Pasted>> pasteSettings(PlayerId player, BlockAddress at, MachineSettings settings) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> setPrivate(PlayerId player, BlockAddress at, boolean closed) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> trust(PlayerId player, BlockAddress at, PlayerId other) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> untrust(PlayerId player, BlockAddress at, PlayerId other) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> setMode(PlayerId player, BlockAddress at, Readout.Mode mode) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> press(PlayerId player, BlockAddress at) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> resetFuse(PlayerId player, BlockAddress at) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> setPipeFace(PlayerId player, BlockAddress at, Face face, PipeFace setting) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> emptyBucket(PlayerId player, BlockAddress at) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> fillBucket(PlayerId player, BlockAddress at) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> addUpgrade(PlayerId player, BlockAddress at, String item) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> removeUpgrade(PlayerId player, BlockAddress at, int index) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> raiseTier(PlayerId player, BlockAddress at, int from) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<SignalSetting>> signalSetting(BlockAddress at) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<StockReading>> stockSensor(PlayerId player, BlockAddress at) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> setStockThresholds(PlayerId player, BlockAddress at, long low, long high) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<List<SwitchChoice>>> switches(PlayerId player, BlockAddress at) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<List<SwitchChoice>>> switches(BlockAddress at) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> setRun(PlayerId player, BlockAddress at, Run run) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> setRun(BlockAddress at, Run run) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> setSwitch(PlayerId player, BlockAddress at, BlockPos switchAt) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> setSwitch(BlockAddress at, BlockPos switchAt) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> linkFrequency(PlayerId player, BlockAddress at, String frequency) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> linkFrequency(BlockAddress at, String frequency) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<List<SwitchChoice>>> frequencySwitches(PlayerId player, BlockAddress at) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<List<SwitchChoice>>> frequencySwitches(BlockAddress at) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> setSwitchFrequency(PlayerId player, BlockAddress at, String frequency) {
        return gone();
    }

    @Override
    public CompletableFuture<Result<Void>> setSwitchFrequency(BlockAddress at, String frequency) {
        return gone();
    }

    private static <T> CompletableFuture<Result<T>> gone() {
        return CompletableFuture.completedFuture(Result.failure(Error.notFound("Test.Gone", "No block")));
    }
}
