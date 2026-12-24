package net.ofatech.technicalcore.domain.liquid;

import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * A block that stores one liquid.
 *
 * @param litres how much it holds; a full block or bucket of water is 1,000
 */
public record TankType(long litres) {

    private static final long MOST = 1_000_000_000_000L;

    public TankType {
        Guard.inRange(litres, 1, MOST, "litres");
    }
}
