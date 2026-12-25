package net.ofatech.technicalcore.domain.structure;

import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;

/** What the checker may ask about the world. It can change nothing. */
public interface Site {

    /**
     * @param block the block type's id, {@link Pattern#AIR} for air
     * @param origin the main cell of that block
     * @param cells every cell it fills
     */
    record Cell(String block, BlockPos origin, Set<BlockPos> cells) {}

    enum Land {
        ALLOWED,
        FORBIDDEN,
        UNKNOWN
    }

    /** @return what stands there, or null if it is not loaded */
    Cell cell(BlockPos at);

    /** @return whether another structure holds this place */
    boolean taken(BlockPos at);

    /** @return whether the main block's owner may build there */
    Land land(BlockPos at);
}
