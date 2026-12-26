package net.ofatech.technicalcore.domain.signal;

import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;

/**
 * A stock sensor's settings and what it can read now.
 *
 * @param face the first relevant face, or null if none
 * @param target the chest or tank's position, or null if it cannot be located
 * @param tank whether the target is a tank
 * @param amount its amount in counted units, or null if it cannot be read
 * @param perUnit counted units per shown unit; thresholds are in shown units
 */
public record StockReading(
        long low,
        long high,
        Face face,
        BlockPos target,
        boolean tank,
        Long amount,
        String unit,
        long perUnit,
        Signal signal) {}
