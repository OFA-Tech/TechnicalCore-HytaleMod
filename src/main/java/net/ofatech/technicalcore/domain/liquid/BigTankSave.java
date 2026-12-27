package net.ofatech.technicalcore.domain.liquid;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.save.SaveFormat;

/** The contents and completion time (0 for none) saved only at the main block. */
public record BigTankSave(TankData contents, long completed) {
    public static final SaveFormat<MachineBlock<BigTankSave>> FORMAT =
            MachineFormats.unreleased(List.of(), BigTankSave::write, BigTankSave::read);

    public BigTankSave {
        Guard.notNull(contents, "contents");
        Guard.inRange(completed, 0, Long.MAX_VALUE, "completion time");
    }

    /** Creates the main's live store on load; a saved amount can exceed today's capacity. */
    public Tank tank(long capacity, ToLongFunction<String> energyValue) {
        return tank(capacity, energyValue, content -> true);
    }

    public Tank tank(long capacity, ToLongFunction<String> energyValue, Predicate<String> takes) {
        Guard.inRange(capacity, 1, TankData.MOST, "capacity");
        long worth = contents.content() == null ? 0 : energyValue.applyAsLong(contents.content());
        return new Tank(ContentKind.LIQUIDS, capacity, contents.priced(worth), takes);
    }

    private void write(Map<String, Object> values) {
        contents.writeContents(values);
        values.put("Completed", completed);
    }

    private static BigTankSave read(Map<String, Object> values) {
        // The shared reader tolerates older blocks with missing settings. Bad field types in this format are damage.
        if ((values.containsKey("Owner") && !(values.get("Owner") instanceof String))
                || (values.containsKey("Trusted") && !(values.get("Trusted") instanceof List<?>))
                || (values.containsKey("Closed") && !(values.get("Closed") instanceof List<?>))) {
            throw new DomainException("Damaged tank access or side settings");
        }
        return new BigTankSave(
                new TankData(
                        (String) values.get("Content"),
                        wholeNumber(values, "Amount"),
                        values.containsKey("Worth") ? wholeNumber(values, "Worth") : 0),
                wholeNumber(values, "Completed"));
    }

    private static long wholeNumber(Map<String, Object> values, String key) {
        return switch (values.get(key)) {
            case Long number -> number;
            case Integer number -> number.longValue();
            case null, default -> throw new DomainException(key + " must be a saved integer");
        };
    }
}
