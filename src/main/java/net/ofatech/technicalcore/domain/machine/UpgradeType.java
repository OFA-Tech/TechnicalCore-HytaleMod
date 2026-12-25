package net.ofatech.technicalcore.domain.machine;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import net.ofatech.technicalcore.domain.guard.Guard;

/** An item that changes the machine it is put into. */
public final class UpgradeType {

    /** Work per second, in percent. The machine uses that much more power too. */
    public static final String SPEED = "technicalcore:speed";

    /** Joules for each job, in percent. */
    public static final String ENERGY = "technicalcore:energy";

    /** What the buffer holds, in percent. */
    public static final String CAPACITY = "technicalcore:capacity";

    /** Jobs at once, as a number. */
    public static final String JOBS = "technicalcore:jobs";

    /** How likely the results by chance are, in percent. */
    public static final String CHANCE = "technicalcore:chance";

    private final String item;
    private final Map<String, Integer> changes;

    private UpgradeType(String item, Map<String, Integer> changes) {
        Guard.notBlank(item, "item");
        this.item = item;
        this.changes = changes;
    }

    /** @return an upgrade that changes nothing yet, to add changes to */
    public static UpgradeType of(String item) {
        return new UpgradeType(item, Map.of());
    }

    /**
     * @param item id of the Hytale item
     * @param speedPercent how much faster the machine works, for example 50. It uses that much more power too.
     */
    public static UpgradeType of(String item, int speedPercent) {
        Guard.inRange(speedPercent, 1, 1_000, "speedPercent");
        return of(item).change(SPEED, speedPercent);
    }

    /**
     * @param value what changes, one of the constants here or the id of an addon's own value
     * @param by how much, added up over all upgrades in a machine: a percentage, or a number for {@link #JOBS}
     */
    public UpgradeType change(String value, int by) {
        Guard.notBlank(value, "value");
        Guard.inRange(by, -1_000, 1_000, value);
        Map<String, Integer> all = new HashMap<>(changes);
        all.put(value, by);
        return new UpgradeType(item, Map.copyOf(all));
    }

    public String item() {
        return item;
    }

    public Map<String, Integer> changes() {
        return changes;
    }

    public int speedPercent() {
        return changes.getOrDefault(SPEED, 0);
    }

    /** @return whether it changes anything our machines read */
    public boolean changesOurMachines() {
        return Stream.of(SPEED, ENERGY, CAPACITY, JOBS, CHANCE).anyMatch(value -> changes.getOrDefault(value, 0) != 0);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof UpgradeType type && type.item.equals(item) && type.changes.equals(changes);
    }

    @Override
    public int hashCode() {
        return Objects.hash(item, changes);
    }

    @Override
    public String toString() {
        return "UpgradeType[" + item + ", " + changes + "]";
    }
}
