package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.rotation.LineSpeed;

/**
 * How a block on a shaft turns.
 *
 * @param speed of this block, in units of {@link LineSpeed#ONE_RPM}; negative is the other way, 0 is standing still
 * @param force joules per turn the engines of its line give, as the slowest part of the line feels it
 * @param load joules per turn its line needs, as the slowest part of the line feels it
 * @param at the blocks to look at when they are the reason the line stands still
 */
public record Turning(long speed, long force, long load, List<BlockPos> at) {}
