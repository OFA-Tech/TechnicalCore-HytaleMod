package net.ofatech.technicalcore.domain.liquid;

import java.util.List;
import java.util.Objects;
import net.ofatech.technicalcore.domain.guard.Guard;

/** A block that stores one liquid. */
public final class TankType {
    private static final long MOST = 1_000_000_000_000L;

    private final long litres;

    private TankType(long litres) {
        Guard.inRange(litres, 1, MOST, "litres");
        this.litres = litres;
    }

    /**
     * @param litres how much it holds; a full block or bucket of water is 1,000
     */
    public static TankType of(long litres) {
        return new TankType(litres);
    }

    public long litres() {
        return litres;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof TankType type && type.litres == litres;
    }

    @Override
    public int hashCode() {
        return Objects.hash(litres);
    }

    @Override
    public String toString() {
        return "TankType" + List.of(litres);
    }
}
