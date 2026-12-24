package net.ofatech.technicalcore.application.addon;

import java.util.concurrent.atomic.AtomicLong;
import net.ofatech.controlcore.api.ClashesApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.technicalcore.api.AddonList;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.BatteryType;
import net.ofatech.technicalcore.domain.machine.FuelType;
import net.ofatech.technicalcore.domain.machine.GeneratorType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rotation.EngineType;

/** Everything other mods can add to. */
public final class AddonLists {

    private final ClashesApi clashes;
    private final Log log;
    private final AtomicLong changes = new AtomicLong();
    private final AddonList<MachineType> machines;
    private final AddonList<GeneratorType> generators;
    private final AddonList<BatteryType> batteries;
    private final AddonList<Cable> cables;
    private final AddonList<FuelType> fuels;
    private final AddonList<UpgradeType> upgrades;
    private final AddonList<EngineType> engines;
    private final AddonList<ConverterType> converters;
    private final AddonList<PipeType> pipes;
    private final AddonList<TankType> tanks;
    private final PipeRules pipeRules;

    public AddonLists(ClashesApi clashes, Log log) {
        this.clashes = clashes;
        this.log = log;
        machines = list("machines", "Machines", "machine");
        generators = list("generators", "Generators", "generator");
        batteries = list("batteries", "Batteries", "battery");
        cables = list("cables", "Cables", "cable");
        fuels = list("fuels", "Fuels", "fuel");
        upgrades = list("upgrades", "Machine upgrades", "upgrade");
        engines = list("engines", "Engines", "engine");
        converters = list("converters", "Converters", "converter");
        pipes = list("pipes", "Pipes", "pipe");
        tanks = list("tanks", "Tanks", "tank");
        pipeRules = new PipeRules(log);
    }

    private <T> AddonList<T> list(String key, String name, String kind) {
        return new AddonListService<>(
                clashes.table("technicalcore:" + key, Text.key("technicalcore.lists." + key, name)),
                kind,
                log,
                changes::incrementAndGet);
    }

    /** @return a number that is another one after every change to a list. Safe to read from any thread. */
    public long changes() {
        return changes.get();
    }

    public AddonList<MachineType> machines() {
        return machines;
    }

    public AddonList<GeneratorType> generators() {
        return generators;
    }

    public AddonList<BatteryType> batteries() {
        return batteries;
    }

    public AddonList<Cable> cables() {
        return cables;
    }

    public AddonList<FuelType> fuels() {
        return fuels;
    }

    public AddonList<UpgradeType> upgrades() {
        return upgrades;
    }

    public AddonList<EngineType> engines() {
        return engines;
    }

    public AddonList<ConverterType> converters() {
        return converters;
    }

    public AddonList<PipeType> pipes() {
        return pipes;
    }

    public AddonList<TankType> tanks() {
        return tanks;
    }

    public PipeRules pipeRules() {
        return pipeRules;
    }
}
