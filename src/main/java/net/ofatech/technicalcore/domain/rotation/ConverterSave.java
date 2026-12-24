package net.ofatech.technicalcore.domain.rotation;

import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.save.SaveFormat;

/**
 * What a converter saves.
 *
 * @param toShaft whether it turns a shaft with electricity, instead of the other way round
 */
public record ConverterSave(boolean toShaft, ConverterData data) {

    public static final SaveFormat<MachineBlock<ConverterSave>> FORMAT = MachineFormats.format(
            (save, values) -> {
                values.put("ToShaft", save.toShaft());
                values.put("Energy", save.data().energy());
                values.put("Thousandths", save.data().thousandths());
            },
            values -> new ConverterSave(
                    (Boolean) values.get("ToShaft"),
                    new ConverterData(
                            ((Number) values.get("Energy")).longValue(),
                            ((Number) values.get("Thousandths")).intValue())));

    public ConverterSave {
        Guard.notNull(data, "data");
    }
}
