package net.ofatech.technicalcore.domain.structure;

import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;

/** A place that keeps a structure from being complete, and what belongs there. */
public record Wrong(BlockPos at, Offset offset, Set<String> wanted, Why why) {

    public enum Why {
        BLOCK,
        /** It is part of another structure. */
        TAKEN,
        /** The owner may not build there. */
        FORBIDDEN,
        /** The main block lies on its side or upside down. */
        UPRIGHT
    }
}
