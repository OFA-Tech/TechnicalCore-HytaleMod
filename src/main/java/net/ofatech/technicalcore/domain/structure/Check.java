package net.ofatech.technicalcore.domain.structure;

import java.util.List;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;

/**
 * What one look at a structure found.
 *
 * @param positions every place it fills, only when complete
 * @param wrong why it is not complete
 * @param unread the places that could not be read
 */
public record Check(State state, Set<BlockPos> positions, List<Wrong> wrong, List<BlockPos> unread) {

    public enum State {
        COMPLETE,
        NOT_COMPLETE,
        CANNOT_TELL
    }

    public Check {
        positions = Set.copyOf(positions);
        wrong = List.copyOf(wrong);
        unread = List.copyOf(unread);
    }
}
