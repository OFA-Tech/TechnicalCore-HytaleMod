package net.ofatech.technicalcore.domain.liquid;

import java.util.Map;
import java.util.regex.Pattern;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.save.SaveFormat;

/**
 * What is in a tank.
 *
 * @param content id in the form {@code modid:name}, lower case, or null if the tank is empty. It is kept as it is when no
 *     installed mod knows it.
 * @param worth joules one unit carried when it was stored, or 0 if it carries none that is known
 */
public record TankData(String content, long amount, long worth) {

    public static final long MOST = 1_000_000_000_000L;

    public static final TankData EMPTY = new TankData(null, 0, 0);

    public static final SaveFormat<MachineBlock<TankData>> FORMAT = MachineFormats.format(
            (data, values) -> {
                if (data.content != null) {
                    values.put("Content", data.content);
                }
                values.put("Amount", data.amount);
                if (data.worth > 0) {
                    values.put("Worth", data.worth);
                }
            },
            values -> new TankData(
                    (String) values.get("Content"), ((Number) values.get("Amount")).longValue(), savedWorth(values)));

    /** A missing value is 0. A damaged one throws, so that the data is kept untouched. */
    public static long savedWorth(Map<?, ?> values) {
        Object worth = values.get("Worth");
        return worth == null ? 0 : ((Number) worth).longValue();
    }

    public TankData(String content, long amount) {
        this(content, amount, 0);
    }

    public TankData {
        // Above these a damaged save would overflow. No tank holds more, and no content carries more.
        if (amount > MOST || worth > 1_000_000) {
            throw new DomainException("No tank holds " + amount + " at " + worth + " joules a unit");
        }
        if (worth < 0 || (content == null && worth != 0)) {
            throw new DomainException("A tank cannot hold " + worth + " joules a unit of " + content);
        }
        if (content == null ? amount != 0 : amount < 1) {
            throw new DomainException("A tank cannot hold " + amount + " of " + content);
        }
        if (content != null && !Id.FORM.matcher(content).matches()) {
            throw new DomainException("An id looks like modid:name in lower case, not " + content);
        }
    }

    /**
     * @param now what a unit carries in this server run, or 0 if nothing says
     * @return the same content with that value, and so little of it that it holds no more energy than before
     */
    public TankData priced(long now) {
        if (content == null || worth == 0 || now == 0 || now == worth) {
            return this;
        }
        long kept = now < worth ? amount : Math.multiplyExact(amount, worth) / now;
        return kept == 0 ? EMPTY : new TankData(content, kept, now);
    }

    /** Apart, because {@link #EMPTY} is made before the other constants of the record. */
    private static final class Id {
        private static final Pattern FORM = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    }
}
