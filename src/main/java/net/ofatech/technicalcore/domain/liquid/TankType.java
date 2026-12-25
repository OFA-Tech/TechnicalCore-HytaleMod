package net.ofatech.technicalcore.domain.liquid;

import java.util.List;
import java.util.Objects;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.pipe.ContentKind;

/** A tank for one content of one kind. */
public final class TankType {
    private static final long MOST = 1_000_000_000_000L;

    private final String kind;
    private final long amount;

    private TankType(String kind, long amount) {
        Guard.notBlank(kind, "kind");
        if (ContentKind.ITEMS.equals(kind)) {
            throw new DomainException("A tank cannot hold items: it holds a liquid, a gas or a kind of your own");
        }
        Guard.inRange(amount, 1, MOST, "amount");
        this.kind = kind;
        this.amount = amount;
    }

    /**
     * @param amount how much it holds, counted as its kind counts; a block or bucket of water is 1,000,000 millilitres
     */
    public static TankType of(String kind, long amount) {
        return new TankType(kind, amount);
    }

    /** @return the id of the content kind it holds */
    public String kind() {
        return kind;
    }

    /** @return how much it holds, counted as its kind counts */
    public long amount() {
        return amount;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof TankType type && type.kind.equals(kind) && type.amount == amount;
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, amount);
    }

    @Override
    public String toString() {
        return "TankType" + List.of(kind, amount);
    }
}
