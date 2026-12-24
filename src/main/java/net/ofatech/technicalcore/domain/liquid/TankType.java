package net.ofatech.technicalcore.domain.liquid;

import java.util.List;
import java.util.Objects;
import net.ofatech.technicalcore.domain.guard.Guard;

/** A block that stores one liquid. */
public final class TankType {
    private static final long MOST = 1_000_000_000_000L;

    private final long millilitres;

    private TankType(long millilitres) {
        Guard.inRange(millilitres, 1, MOST, "millilitres");
        this.millilitres = millilitres;
    }

    /**
     * @param millilitres how much it holds; a full block or bucket of water is 1,000,000
     */
    public static TankType of(long millilitres) {
        return new TankType(millilitres);
    }

    public long millilitres() {
        return millilitres;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof TankType type && type.millilitres == millilitres;
    }

    @Override
    public int hashCode() {
        return Objects.hash(millilitres);
    }

    @Override
    public String toString() {
        return "TankType" + List.of(millilitres);
    }
}
