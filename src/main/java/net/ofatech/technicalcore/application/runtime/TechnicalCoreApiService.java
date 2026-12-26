package net.ofatech.technicalcore.application.runtime;

import com.google.auto.service.AutoService;
import net.ofatech.technicalcore.api.AddonList;
import net.ofatech.technicalcore.api.BlocksApi;
import net.ofatech.technicalcore.api.TechnicalCoreApi;
import net.ofatech.technicalcore.api.TechnicalCoreEvents;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.energy.SunStrength;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.liquid.ContentEnergy;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.DiggerType;
import net.ofatech.technicalcore.domain.machine.FuelType;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.machine.UserType;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.PipeGuard;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.signal.SignalType;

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
    public AddonList<SourceType> sources() {
        return lists.sources();
    }

    @Override
    public AddonList<SignalType> signals() {
        return lists.signals();
    }

    @Override
    public AddonList<DiggerType> diggers() {
        return lists.diggers();
    }

    @Override
    public AddonList<UserType> users() {
        return lists.users();
    }

    @Override
    public AddonList<StoreType> stores() {
        return lists.stores();
    }

    @Override
    public AddonList<LineType> lines() {
        return lists.lines();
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
    public AddonList<RecipeType> recipes() {
        return lists.recipes();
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
    public AddonList<ContentEnergy> contentEnergies() {
        return lists.contentEnergies();
    }

    @Override
    public AddonList<PowerKind> powerKinds() {
        return lists.powerKinds();
    }

    @Override
    public AddonList<SunStrength> sunStrengths() {
        return lists.sunStrengths();
    }

    @Override
    public AddonList<ContentKind> contentKinds() {
        return lists.contentKinds();
    }

    @Override
    public Subscription guardPipes(String modId, PipeGuard guard) {
        return lists.pipeRules().guard(modId, guard);
    }
}
