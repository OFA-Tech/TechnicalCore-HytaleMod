package net.ofatech.technicalcore.domain.rotation;

import java.util.List;
import java.util.Map;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.save.SaveFormat;

/**
 * What a fuse saved: the face it stays joined on, the line's load and the engines'
 * force when it opened. A closed fuse keeps no face; it is saved only to keep its owner. Version 1.
 */
public record FuseSave(Face kept, long load, long force) {
    public static final SaveFormat<MachineBlock<FuseSave>> FORMAT =
            MachineFormats.unreleased(List.of(), FuseSave::write, FuseSave::read);

    public static final FuseSave CLOSED = new FuseSave(null, 0, 0);

    public FuseSave {
        Guard.inRange(load, 0, Long.MAX_VALUE, "load");
        Guard.inRange(force, 0, Long.MAX_VALUE, "force");
    }

    private void write(Map<String, Object> values) {
        values.put("Kept", kept == null ? "NONE" : kept.name());
        values.put("Load", load);
        values.put("Force", force);
    }

    private static FuseSave read(Map<String, Object> values) {
        return new FuseSave(
                "NONE".equals(values.get("Kept")) ? null : Face.valueOf((String) values.get("Kept")),
                wholeNumber(values, "Load"),
                wholeNumber(values, "Force"));
    }

    private static long wholeNumber(Map<String, Object> values, String key) {
        return switch (values.get(key)) {
            case Long number -> number;
            case Integer number -> number.longValue();
            case null, default -> throw new DomainException(key + " must be a saved integer");
        };
    }
}
