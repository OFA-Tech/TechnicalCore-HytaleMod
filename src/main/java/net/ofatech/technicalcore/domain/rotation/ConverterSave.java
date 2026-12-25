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
 * @param heat heat a boiler has taken in, not used yet
 * @param opened energy an engine has taken out of its gas, not used yet
 */
public record ConverterSave(
        boolean toShaft, ConverterData data, TankData liquid, TankData gas, long heat, long opened) {

    public static final ConverterSave NEW = new ConverterSave(false, new ConverterData(0, 0));

    public static final SaveFormat<MachineBlock<ConverterSave>> FORMAT = MachineFormats.format(
            // Version 2 may hold a memory, which an older jar would drop, version 3 names the kind of power.
            java.util.List.of(java.util.function.UnaryOperator.identity(), java.util.function.UnaryOperator.identity()),
            (save, values) -> {
                values.put("ToShaft", save.toShaft);
                values.put("Energy", save.data.energy());
                values.put("Thousandths", save.data.thousandths());
                put(values, "Liquid", save.liquid);
                put(values, "Gas", save.gas);
                if (save.heat > 0) {
                    values.put("Heat", save.heat);
                }
                if (save.opened > 0) {
                    values.put("Opened", save.opened);
                }
            },
            ConverterSave::read);

    public ConverterSave {
        Guard.notNull(data, "data");
        Guard.notNull(liquid, "liquid");
        Guard.notNull(gas, "gas");
        if (heat < 0 || opened < 0) {
            throw new DomainException("A converter cannot hold " + Math.min(heat, opened) + " joules");
        }
    }

    public ConverterSave(boolean toShaft, ConverterData data) {
        this(toShaft, data, TankData.EMPTY, TankData.EMPTY, 0, 0);
    }

    private static ConverterSave read(Map<String, Object> values) {
        ConverterData data = new ConverterData(number(values, "Energy"), (int) number(values, "Thousandths"));
        TankData liquid = tank(values, "Liquid");
        long heat = values.containsKey("Heat") ? number(values, "Heat") : 0;
        long opened = values.containsKey("Opened") ? number(values, "Opened") : 0;
        // "Joules" did not say which of the two it was. Only a boiler has liquid, only an engine a buffer; when neither
        // tells, it counts as both, so no shape takes it and it stays as it is.
        if (values.containsKey("Joules")) {
            boolean engine = data.energy() > 0 || data.thousandths() > 0;
            heat = engine ? 0 : number(values, "Joules");
            opened = liquid.equals(TankData.EMPTY) ? number(values, "Joules") : 0;
        }
        return new ConverterSave((Boolean) values.get("ToShaft"), data, liquid, tank(values, "Gas"), heat, opened);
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
