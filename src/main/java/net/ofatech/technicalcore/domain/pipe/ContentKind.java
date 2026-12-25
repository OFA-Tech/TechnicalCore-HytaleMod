package net.ofatech.technicalcore.domain.pipe;

import java.util.List;
import java.util.Objects;
import net.ofatech.technicalcore.domain.guard.Guard;

/** A sort of content that is counted, rests in a container and moves through pipes. */
public final class ContentKind {

    public static final String ITEMS = "technicalcore:items";
    public static final String LIQUIDS = "technicalcore:liquids";
    public static final String GASES = "technicalcore:gases";

    private final String name;
    private final String unit;
    private final long perUnit;

    private ContentKind(String name, String unit, long perUnit) {
        this.name = name;
        Guard.notBlank(name, "name");
        this.unit = Objects.requireNonNull(unit, "unit");
        Guard.inRange(perUnit, 1, 1_000_000_000L, "perUnit");
        this.perUnit = perUnit;
    }

    /**
     * @param name translation key of its name
     * @param unit what screens write after an amount, such as L
     * @param perUnit how many of the counted units make one shown unit, such as 1,000 millilitres for a litre
     */
    public static ContentKind of(String name, String unit, long perUnit) {
        return new ContentKind(name, unit, perUnit);
    }

    public String name() {
        return name;
    }

    public String unit() {
        return unit;
    }

    public long perUnit() {
        return perUnit;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ContentKind kind
                && kind.name.equals(name)
                && kind.unit.equals(unit)
                && kind.perUnit == perUnit;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, unit, perUnit);
    }

    @Override
    public String toString() {
        return "ContentKind" + List.of(name, unit, perUnit);
    }
}
