package net.ofatech.technicalcore.domain.rule;

import java.util.Set;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.model.PlayerId;

/**
 * What an addon's code sees of its block. Use it only during the call.
 *
 * @param owner who placed it, or null
 * @param items ids of what is in its input slots
 */
public record BlockView(BlockAddress at, PlayerId owner, Surroundings around, Set<String> items) {

    public BlockView(BlockAddress at, PlayerId owner, Surroundings around) {
        this(at, owner, around, Set.of());
    }
}
