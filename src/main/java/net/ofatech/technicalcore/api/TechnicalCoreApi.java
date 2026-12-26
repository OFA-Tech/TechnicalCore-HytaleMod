package net.ofatech.technicalcore.api;

import java.util.Optional;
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

/**
 * Entry point for other mods. Available once this mod finished {@code setup()}; declare this mod
 * in your manifest {@code Dependencies} (or {@code OptionalDependencies}) so it loads first.
 *
 * <pre>{@code
 * TechnicalCoreApi.find().ifPresent(api -> api.events().subscribe(PlayerJoined.class, e -> welcome(e.player())));
 * }</pre>
 */
public interface TechnicalCoreApi {

    /** Version of this API contract (semantic versioning). */
    String VERSION = "1.0.0";

    /**
     * @return the running API
     * @throws IllegalStateException if the mod is not loaded or not set up yet
     */
    static TechnicalCoreApi get() {
        return TechnicalCoreApiProvider.get();
    }

    /** @return the running API, or empty if the mod is not loaded or not set up yet */
    static Optional<TechnicalCoreApi> find() {
        return TechnicalCoreApiProvider.find();
    }

    default String apiVersion() {
        return VERSION;
    }

    TechnicalCoreEvents events();

    /** @return the placed blocks: read them, or change them for a player */
    BlocksApi blocks();

    /** @return the machines that turn items into other items with electricity */
    AddonList<MachineType> machines();

    /** @return the blocks that make power: generators for cables and engines for shafts */
    AddonList<SourceType> sources();

    /** Blocks of addons that use power. */
    AddonList<UserType> users();

    /** Blocks that break or place one block at a time, only in claims their owner holds. */
    AddonList<DiggerType> diggers();

    /**
     * Blocks that give a signal a machine can run by. A block of your mod needs the {@code TechnicalCoreBlock}
     * component with kind {@code Signal} and the id you add it here with.
     */
    AddonList<SignalType> signals();

    /** @return the blocks that store power, such as batteries */
    AddonList<StoreType> stores();

    /** @return the blocks that carry power, such as cables */
    AddonList<LineType> lines();

    /** @return fuels on top of what Hytale already counts as fuel; an entry here wins over Hytale's burn time */
    AddonList<FuelType> fuels();

    /** @return the items that improve a machine */
    AddonList<UpgradeType> upgrades();

    /** @return recipes with results that only come by chance, on top of the recipes of Hytale's benches */
    AddonList<RecipeType> recipes();

    /** @return the blocks that turn rotation into electricity and back */
    AddonList<ConverterType> converters();

    /** @return the blocks that move items and liquids between containers */
    AddonList<PipeType> pipes();

    /** @return the blocks that store a liquid */
    AddonList<TankType> tanks();

    /** The energy a unit of a content carries, by content id, such as our steam. */
    AddonList<ContentEnergy> contentEnergies();

    /** What tanks can hold and pipes can move. Items, liquids and gases are ours. */
    AddonList<ContentKind> contentKinds();

    /** Kinds of power that addons add. Lines, stores and sources name them by their id. */
    AddonList<PowerKind> powerKinds();

    /** How strong the sun is in each world. */
    AddonList<SunStrength> sunStrengths();

    /**
     * For protection mods. A pipe works while its owner is away, so no event of a player tells you what it does. Your
     * guard is asked about both ends of every move, and one refusal is enough.
     *
     * @param modId your mod, named in the log if the guard fails
     * @return close it to stop being asked
     */
    Subscription guardPipes(String modId, PipeGuard guard);
}
