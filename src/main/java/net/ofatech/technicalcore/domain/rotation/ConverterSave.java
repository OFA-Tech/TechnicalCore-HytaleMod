package net.ofatech.technicalcore.domain.rotation;

import java.util.Map;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.save.SaveFormat;

/**
 * What a converter saves.
 *
 * @param toShaft whether it turns a shaft with electricity, instead of the other way round
 * @param liquid what a boiler has to boil
 * @param gas what a boiler has made or an engine has to run on
 * @param joules heat a boiler has taken in, or energy an engine has taken out of its gas, not used yet
 */
public record ConverterSave(boolean toShaft, ConverterData data, TankData liquid, TankData gas, long joules) {

    public static final ConverterSave NEW = new ConverterSave(false, new ConverterData(0, 0));

    public static final SaveFormat<MachineBlock<ConverterSave>> FORMAT = MachineFormats.format(
            (save, values) -> {
                values.put("ToShaft", save.toShaft);
                values.put("Energy", save.data.energy());
                values.put("Thousandths", save.data.thousandths());
                put(values, "Liquid", save.liquid);
                put(values, "Gas", save.gas);
                if (save.joules > 0) {
                    values.put("Joules", save.joules);
                }
            },
            values -> new ConverterSave(
                    (Boolean) values.get("ToShaft"),
                    new ConverterData(number(values, "Energy"), (int) number(values, "Thousandths")),
                    tank(values, "Liquid"),
                    tank(values, "Gas"),
                    values.containsKey("Joules") ? number(values, "Joules") : 0));

    public ConverterSave {
        Guard.notNull(data, "data");
        Guard.notNull(liquid, "liquid");
        Guard.notNull(gas, "gas");
        if (joules < 0) {
            throw new DomainException("A converter cannot hold " + joules + " joules");
        }
    }

    public ConverterSave(boolean toShaft, ConverterData data) {
        this(toShaft, data, TankData.EMPTY, TankData.EMPTY, 0);
    }

    private static void put(Map<String, Object> values, String name, TankData tank) {
        if (tank.content() != null) {
            values.put(name, tank.content());
            values.put(name + "Amount", tank.amount());
            values.put(name + "Worth", tank.worth());
        }
    }

    private static TankData tank(Map<String, Object> values, String name) {
        return values.containsKey(name)
                ? new TankData(
                        (String) values.get(name), number(values, name + "Amount"), number(values, name + "Worth"))
                : TankData.EMPTY;
    }

    private static long number(Map<String, Object> values, String name) {
        return ((Number) values.get(name)).longValue();
    }
}
