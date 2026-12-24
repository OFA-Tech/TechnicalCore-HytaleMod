package net.ofatech.technicalcore.application.runtime;

import com.google.auto.service.AutoService;
import net.ofatech.technicalcore.api.AddonList;
import net.ofatech.technicalcore.api.BlocksApi;
import net.ofatech.technicalcore.api.TechnicalCoreApi;
import net.ofatech.technicalcore.api.TechnicalCoreEvents;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.BatteryType;
import net.ofatech.technicalcore.domain.machine.FuelType;
import net.ofatech.technicalcore.domain.machine.GeneratorType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.pipe.PipeGuard;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rotation.EngineType;

@AutoService(TechnicalCoreApi.class)
public final class TechnicalCoreApiService implements TechnicalCoreApi {

    private final TechnicalCoreEvents events;
    private final AddonLists lists;
    private final BlocksApi blocks;

    public TechnicalCoreApiService(TechnicalCoreEvents events, AddonLists lists, BlocksApi blocks) {
        this.events = events;
        this.lists = lists;
        this.blocks = blocks;
    }

    @Override
    public TechnicalCoreEvents events() {
        return events;
    }

    @Override
    public BlocksApi blocks() {
        return blocks;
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

    @Override
    public AddonList<EngineType> engines() {
        return lists.engines();
    }

    @Override
    public AddonList<ConverterType> converters() {
        return lists.converters();
    }

    @Override
    public AddonList<PipeType> pipes() {
        return lists.pipes();
    }

    @Override
    public AddonList<TankType> tanks() {
        return lists.tanks();
    }

    @Override
    public Subscription guardPipes(String modId, PipeGuard guard) {
        return lists.pipeRules().guard(modId, guard);
    }
}
