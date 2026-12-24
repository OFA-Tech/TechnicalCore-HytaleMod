package net.ofatech.technicalcore.application.runtime;

import com.google.auto.service.AutoService;
import net.ofatech.technicalcore.api.AddonList;
import net.ofatech.technicalcore.api.TechnicalCoreApi;
import net.ofatech.technicalcore.api.TechnicalCoreEvents;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.machine.BatteryType;
import net.ofatech.technicalcore.domain.machine.FuelType;
import net.ofatech.technicalcore.domain.machine.GeneratorType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;

@AutoService(TechnicalCoreApi.class)
public final class TechnicalCoreApiService implements TechnicalCoreApi {

    private final TechnicalCoreEvents events;
    private final AddonLists lists;

    public TechnicalCoreApiService(TechnicalCoreEvents events, AddonLists lists) {
        this.events = events;
        this.lists = lists;
    }

    @Override
    public TechnicalCoreEvents events() {
        return events;
    }

    @Override
    public AddonList<MachineType> machines() {
        return lists.machines();
    }

    @Override
    public AddonList<GeneratorType> generators() {
        return lists.generators();
    }

    @Override
    public AddonList<BatteryType> batteries() {
        return lists.batteries();
    }

    @Override
    public AddonList<Cable> cables() {
        return lists.cables();
    }

    @Override
    public AddonList<FuelType> fuels() {
        return lists.fuels();
    }

    @Override
    public AddonList<UpgradeType> upgrades() {
        return lists.upgrades();
    }
}
