package net.ofatech.technicalcore.api;

import java.util.concurrent.CompletableFuture;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.signal.Signal;
import net.ofatech.technicalcore.domain.structure.Check;
import net.ofatech.technicalcore.domain.structure.Shape;

/**
 * The placed machines, generators, batteries, cables, pipes, tanks and turning blocks. Only loaded blocks of a world itself are found, not blocks on
 * something that moves.
 *
 * <p>Call it from any thread, and never wait for an answer on a world's thread: that world gives the answer. What you
 * chain to the answer may run on the world's thread. A world that does not answer in time gives
 * {@code Machine.NoAnswer}; the change may then still happen later.
 *
 * <p>Every change acts for a player and is checked like a click on the block's screen: the player is in that world and
 * in reach, is the owner or an admin unless the call says otherwise, and pays with the items they carry.
 */
public interface BlocksApi {

    /** Reads a block for your mod, also a private one. Ask yourself whether the player you show it to may see it. */
    CompletableFuture<Result<Readout>> read(BlockAddress at);

    /**
     * Looks at what stands around a block, as a machine of that shape there would. It takes no place, saves nothing and
     * changes nothing. The block's rotation says where its front points.
     *
     * @param owner who must be allowed to build at every place, or null for land nobody claimed
     * @return which places are wrong or could not be read
     */
    CompletableFuture<Result<Check>> checkShape(BlockAddress main, PlayerId owner, Shape shape);

    /** @param open whether cables connect to this face */
    CompletableFuture<Result<Void>> setFace(PlayerId player, BlockAddress at, Face face, boolean open);

    /** @param closed whether only the owner and admins may use and break it */
    CompletableFuture<Result<Void>> setPrivate(PlayerId player, BlockAddress at, boolean closed);

    /**
     * What a signal block says now, from any thread. It checks no claim and no private setting: it is for mods, not
     * for players. A place with no signal block of ours answers {@link Signal#UNKNOWN}.
     */
    CompletableFuture<Result<Signal>> signal(BlockAddress at);

    /** Switches a converter. */
    CompletableFuture<Result<Void>> setMode(PlayerId player, BlockAddress at, Readout.Mode mode);

    /** Turns a hand crank for a while. Everyone who may use the block can do it. */
    CompletableFuture<Result<Void>> press(PlayerId player, BlockAddress at);

    /**
     * Sets what one face of a pipe does. To pull or push, the player must also be allowed to use the block beside it.
     */
    CompletableFuture<Result<Void>> setPipeFace(PlayerId player, BlockAddress at, Face face, PipeFace setting);

    /** Pours one full bucket the player carries into a tank, all of it or nothing. */
    CompletableFuture<Result<Void>> emptyBucket(PlayerId player, BlockAddress at);

    /** Fills one empty bucket the player carries from a tank. */
    CompletableFuture<Result<Void>> fillBucket(PlayerId player, BlockAddress at);

    /** @param item id of an upgrade item the player carries */
    CompletableFuture<Result<Void>> addUpgrade(PlayerId player, BlockAddress at, String item);

    /** @param index which upgrade of {@link Readout#upgrades()}, from 0 */
    CompletableFuture<Result<Void>> removeUpgrade(PlayerId player, BlockAddress at, int index);

    /** @param from the tier it has now, so that asking twice does not buy two tiers */
    CompletableFuture<Result<Void>> raiseTier(PlayerId player, BlockAddress at, int from);
}
