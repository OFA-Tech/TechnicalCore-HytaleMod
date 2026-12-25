package net.ofatech.technicalcore.domain.rule;

import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.model.PlayerId;

/**
 * What an addon's code sees of its block. Use it only during the call.
 *
 * @param owner who placed it, or null
 * @param items ids of what is in its input slots
 * @param tier from 1, always 1 for a block without tiers
 * @param upgrades what the upgrades in it add up to, by value, also values of addons
 * @param memory what this block remembers
 */
public record BlockView(
        BlockAddress at,
        PlayerId owner,
        Surroundings around,
        Set<String> items,
        int tier,
        Map<String, Integer> upgrades,
        Memory memory) {

    public BlockView(BlockAddress at, PlayerId owner, Surroundings around, Set<String> items) {
        this(at, owner, around, items, 1, Map.of(), new Memory());
    }

    public BlockView(BlockAddress at, PlayerId owner, Surroundings around) {
        this(at, owner, around, Set.of());
    }
}
