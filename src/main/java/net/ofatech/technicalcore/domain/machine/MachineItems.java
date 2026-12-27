package net.ofatech.technicalcore.domain.machine;

import java.util.Optional;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.BigTankSave;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.rotation.ConverterSave;
import net.ofatech.technicalcore.domain.save.Loaded;
import net.ofatech.technicalcore.domain.save.SaveFormat;
import net.ofatech.technicalcore.domain.save.SavedData;

/**
 * What a block's item keeps. Empty means a plain item, so it stacks. A block whose data could not be read gives its
 * item that data untouched: use {@link Loaded#saved()}.
 */
public final class MachineItems {

    private MachineItems() {}

    public static Optional<SavedData> battery(String type, long charge) {
        return charge == 0
                ? Optional.empty()
                : Optional.of(MachineFormats.BATTERY.write(new MachineBlock<>(type, Access.NOBODY, charge)));
    }

    public static Optional<SavedData> generator(String type, Generator.Broken broken) {
        return broken.burnMillis() == 0 && broken.fuel().equals(TankData.EMPTY)
                ? Optional.empty()
                : Optional.of(MachineFormats.GENERATOR.write(new MachineBlock<>(
                        type, Access.NOBODY, new GeneratorData(broken.burnMillis(), 0, 0, broken.fuel()))));
    }

    public static Optional<SavedData> tank(String type, TankData data) {
        return data.equals(TankData.EMPTY)
                ? Optional.empty()
                : Optional.of(TankData.FORMAT.write(new MachineBlock<>(type, Access.NOBODY, data)));
    }

    public static Optional<SavedData> bigTank(String type, TankData contents) {
        return contents.equals(TankData.EMPTY)
                ? Optional.empty()
                : Optional.of(BigTankSave.FORMAT.write(
                        new MachineBlock<>(type, Access.NOBODY, new BigTankSave(contents, 0))));
    }

    /** @return the item of a converter that holds a liquid, a gas or heat */
    public static Optional<SavedData> converter(String type, ConverterSave save) {
        return Optional.of(ConverterSave.FORMAT.write(new MachineBlock<>(type, Access.NOBODY, save)));
    }

    /** Reads an item that is being placed. The player who places it becomes the owner. */
    public static <D> Loaded<MachineBlock<D>> placed(
            SaveFormat<MachineBlock<D>> format, SavedData item, PlayerId placer) {
        Loaded<MachineBlock<D>> loaded = format.read(item);
        if (loaded.value().isFailure()) {
            return loaded;
        }
        MachineBlock<D> block = loaded.value().value();
        Access owner = new Access(placer, false);
        if (placer != null && placer.equals(block.access().owner())) {
            owner = owner.withTrusted(block.access().trusted());
        }
        Setup setup = MachineFormats.setup(item);
        Set<Face> closed = setup == null ? Set.of() : setup.closed();
        SavedData placed = format.write(new MachineBlock<>(block.type(), owner, closed, block.data()));
        return format.read(placed.with("Power", item.values().get("Power")));
    }
}
