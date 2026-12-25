package net.ofatech.technicalcore.domain.ports.game;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.result.Result;

/**
 * The one way our machines change blocks in the world. Call it on the world's thread, outside its tick systems.
 *
 * @param <S> an item stack
 */
public interface BlockChanger<S> {

    /** The error code of a change refused only because this tick has had enough of them. */
    String BUSY = "Blocks.Busy";

    /** What stands at a place, as far as our machines care. */
    enum Spot {
        EMPTY,
        BLOCK,
        /** It holds something, is a crop or another machine, or can never be broken. */
        KEPT,
        /** Another block may be resting on it, so breaking it could drop that one. */
        SUPPORTS,
        NOT_LOADED
    }

    /** @param cells every place the block there fills; only the asked one if there is none */
    record Look(Spot spot, Set<BlockPos> cells) {}

    Look look(BlockPos at);

    /** @return whether the place is in a claim this player owns; trust in another claim does not count */
    boolean owns(PlayerId owner, BlockPos at);

    /** @return false while the claims cannot be read, when no answer about land may be trusted */
    default boolean claimsReadable() {
        return true;
    }

    /** A block that was asked for and may be broken now. */
    interface Break<S> {

        /** @return what it would drop; not yours until {@link #finish} returns it */
        List<S> preview();

        Result<List<S>> finish();
    }

    /** @param modId whose machine asks */
    Result<Break<S>> prepareBreak(String modId, PlayerId owner, BlockPos machine, BlockPos at);

    /** @return the block this item places, or empty if a machine may not place it */
    Optional<String> placeable(S item);

    /** @return the places the block would fill there */
    Set<BlockPos> cells(BlockPos at, String blockId);

    Result<Void> place(String modId, PlayerId owner, BlockPos machine, BlockPos at, String blockId);
}
