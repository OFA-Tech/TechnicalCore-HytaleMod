package net.ofatech.technicalcore.domain.rule;

import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.model.PlayerId;

/**
 * What an addon's code sees of its block. Use it only during the call.
 *
 * @param owner who placed it, or null
 */
public record BlockView(BlockAddress at, PlayerId owner, Surroundings around) {}
