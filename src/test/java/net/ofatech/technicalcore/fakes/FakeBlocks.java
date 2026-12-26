package net.ofatech.technicalcore.fakes;

import java.util.concurrent.CompletableFuture;
import net.ofatech.technicalcore.api.BlocksApi;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.signal.Signal;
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
    public CompletableFuture<Result<Void>> setPrivate(PlayerId player, BlockAddress at, boolean closed) {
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

    private static <T> CompletableFuture<Result<T>> gone() {
        return CompletableFuture.completedFuture(Result.failure(Error.notFound("Test.Gone", "No block")));
    }
}
