package net.ofatech.technicalcore.domain.liquid;

import java.util.regex.Pattern;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.save.SaveFormat;

/**
 * What is in a tank.
 *
 * @param liquid id in the form {@code modid:name}, lower case, or null if the tank is empty. It is kept as it is when no
 *     installed mod knows it.
 */
public record TankData(String liquid, long millilitres) {

    public static final TankData EMPTY = new TankData(null, 0);

    public static final SaveFormat<MachineBlock<TankData>> FORMAT = MachineFormats.format(
            (data, values) -> {
                if (data.liquid != null) {
                    values.put("Liquid", data.liquid);
                }
                values.put("Millilitres", data.millilitres);
            },
            values -> new TankData((String) values.get("Liquid"), ((Number) values.get("Millilitres")).longValue()));

    public TankData {
        if (liquid == null ? millilitres != 0 : millilitres < 1) {
            throw new DomainException("A tank cannot hold " + millilitres + " millilitres of " + liquid);
        }
        if (liquid != null && !Id.FORM.matcher(liquid).matches()) {
            throw new DomainException("A liquid id looks like modid:name in lower case, not " + liquid);
        }
    }

    /** Apart, because {@link #EMPTY} is made before the other constants of the record. */
    private static final class Id {
        private static final Pattern FORM = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    }
}
