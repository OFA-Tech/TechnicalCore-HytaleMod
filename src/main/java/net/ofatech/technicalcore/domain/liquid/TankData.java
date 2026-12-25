package net.ofatech.technicalcore.domain.liquid;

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
 */
public record TankData(String content, long amount) {

    public static final TankData EMPTY = new TankData(null, 0);

    public static final SaveFormat<MachineBlock<TankData>> FORMAT = MachineFormats.format(
            (data, values) -> {
                if (data.content != null) {
                    values.put("Content", data.content);
                }
                values.put("Amount", data.amount);
            },
            values -> new TankData((String) values.get("Content"), ((Number) values.get("Amount")).longValue()));

    public TankData {
        if (content == null ? amount != 0 : amount < 1) {
            throw new DomainException("A tank cannot hold " + amount + " of " + content);
        }
        if (content != null && !Id.FORM.matcher(content).matches()) {
            throw new DomainException("An id looks like modid:name in lower case, not " + content);
        }
    }

    /** Apart, because {@link #EMPTY} is made before the other constants of the record. */
    private static final class Id {
        private static final Pattern FORM = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    }
}
