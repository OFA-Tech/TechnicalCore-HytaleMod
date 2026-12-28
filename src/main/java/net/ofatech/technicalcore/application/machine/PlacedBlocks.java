package net.ofatech.technicalcore.application.machine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.FrequenciesApi;
import net.ofatech.controlcore.domain.model.frequency.Frequency;
import net.ofatech.technicalcore.api.AddonList;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.energy.CableData;
import net.ofatech.technicalcore.domain.energy.Device;
import net.ofatech.technicalcore.domain.energy.EnergyLines;
import net.ofatech.technicalcore.domain.energy.HeatLoad;
import net.ofatech.technicalcore.domain.energy.LineStatus;
import net.ofatech.technicalcore.domain.energy.PowerGrid;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.energy.Shares;
import net.ofatech.technicalcore.domain.energy.Step;
import net.ofatech.technicalcore.domain.energy.WirelessTransfer;
import net.ofatech.technicalcore.domain.event.BlockEvent;
import net.ofatech.technicalcore.domain.event.JobFinished;
import net.ofatech.technicalcore.domain.event.JobStarted;
import net.ofatech.technicalcore.domain.event.LinePaused;
import net.ofatech.technicalcore.domain.event.MachineStopped;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.line.Line;
import net.ofatech.technicalcore.domain.liquid.BigTankBreak;
import net.ofatech.technicalcore.domain.liquid.BigTankSave;
import net.ofatech.technicalcore.domain.liquid.Bucket;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.liquid.Contents;
import net.ofatech.technicalcore.domain.liquid.MachineTanks;
import net.ofatech.technicalcore.domain.liquid.Sink;
import net.ofatech.technicalcore.domain.liquid.Tank;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.Battery;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.DiggerType;
import net.ofatech.technicalcore.domain.machine.Generator;
import net.ofatech.technicalcore.domain.machine.GeneratorData;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.Job;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.Machine;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineData;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.machine.MachineItems;
import net.ofatech.technicalcore.domain.machine.MachineState;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Problem;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.Recipe;
import net.ofatech.technicalcore.domain.machine.RecipeHeat;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.Setup;
import net.ofatech.technicalcore.domain.machine.SideMode;
import net.ofatech.technicalcore.domain.machine.Slots;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.machine.TankLine;
import net.ofatech.technicalcore.domain.machine.Turning;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.machine.UserType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.Container;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeGrid;
import net.ofatech.technicalcore.domain.pipe.PipeSave;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.pipe.PipeUse;
import net.ofatech.technicalcore.domain.ports.event.EventPublisher;
import net.ofatech.technicalcore.domain.ports.game.BlockChanger;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.rotation.Converter;
import net.ofatech.technicalcore.domain.rotation.ConverterData;
import net.ofatech.technicalcore.domain.rotation.ConverterSave;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rotation.FuelEngine;
import net.ofatech.technicalcore.domain.rotation.Fuse;
import net.ofatech.technicalcore.domain.rotation.FuseSave;
import net.ofatech.technicalcore.domain.rotation.LineSpeed;
import net.ofatech.technicalcore.domain.rotation.Part;
import net.ofatech.technicalcore.domain.rotation.ShaftGrid;
import net.ofatech.technicalcore.domain.rotation.ShaftLines;
import net.ofatech.technicalcore.domain.rotation.ShareMotor;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.DiggerRule;
import net.ofatech.technicalcore.domain.rule.Finish;
import net.ofatech.technicalcore.domain.rule.Fuel;
import net.ofatech.technicalcore.domain.rule.JobView;
import net.ofatech.technicalcore.domain.rule.MachineRule;
import net.ofatech.technicalcore.domain.rule.MachineView;
import net.ofatech.technicalcore.domain.rule.Memory;
import net.ofatech.technicalcore.domain.rule.Next;
import net.ofatech.technicalcore.domain.rule.RuleCalls;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.domain.rule.SourceRule;
import net.ofatech.technicalcore.domain.save.Loaded;
import net.ofatech.technicalcore.domain.save.SaveFormat;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.signal.Run;
import net.ofatech.technicalcore.domain.signal.Signal;
import net.ofatech.technicalcore.domain.signal.SignalType;
import net.ofatech.technicalcore.domain.signal.StockReading;
import net.ofatech.technicalcore.domain.signal.SwitchChoice;
import net.ofatech.technicalcore.domain.signal.Wiring;
import net.ofatech.technicalcore.domain.structure.Check;
import net.ofatech.technicalcore.domain.structure.Ground;
import net.ofatech.technicalcore.domain.structure.Holdings;
import net.ofatech.technicalcore.domain.structure.Offset;
import net.ofatech.technicalcore.domain.structure.Pattern;
import net.ofatech.technicalcore.domain.structure.Shape;
import net.ofatech.technicalcore.domain.structure.Site;
import net.ofatech.technicalcore.domain.structure.Wrong;

/**
 * Our blocks in the loaded areas of one block grid. It decides what they do, what they save and what they leave behind.
 * Not thread safe: use it on the world thread.
 *
 * @param <S> an item stack
 */
public final class PlacedBlocks<S> {

    /** Energy that moved since the last save can shift after a crash. Moved items are saved at once. */
    private static final int SAVE_MILLIS = 5_000;

    /**
     * What a broken block leaves behind, next to one item of the block itself. The game must not drop that item as
     * well, or it is duplicated. The items in its slots are not included, because Hytale drops those.
     *
     * @param item what the item of the block itself keeps; empty for a plain item
     * @param energyLost joules nobody gets
     */
    public record Removed<S>(List<S> drops, Optional<SavedData> item, long energyLost) {}

    private static final class Block<S> {
        private final BlockKind kind;
        private final String type;
        private final BlockHost<S> host;
        private Body<S> body;
        private Access access;
        /** The lines its device or cable is on. */
        private PowerGrid grid;
        /** Where its second device is, such as the line it gives to. */
        private PowerGrid second;
        /** The faces that connect to no cable. */
        private Set<Face> closed;

        private SavedData lastSaved;
        /** What its addon's code remembers, as it is saved, or null. */
        private Object memory;
        /** The kind of power its save names, or null. */
        private Object power;
        /** The error that stopped it, or null. */
        private Throwable stoppedBy;

        private Face facing;
        /** Its entry in the addon lists when it was loaded, or null. */
        private Object entry;

        private Object kindEntry;
        /** The same object as long as it is the same block for a player, also after its entry changed. */
        private Object identity = this;

        private Block(
                BlockKind kind,
                String type,
                BlockHost<S> host,
                Body<S> body,
                Access access,
                Set<Face> closed,
                SavedData lastSaved) {
            this.kind = kind;
            this.type = type;
            this.host = host;
            this.body = body;
            this.access = access;
            this.closed = closed;
            this.lastSaved = lastSaved;
        }
    }

    /** What differs between the kinds of blocks. */
    private interface Body<S> {

        /** @return what to save, or null if there is nothing yet */
        SavedData data(Access access, Set<Face> closed);

        Removed<S> breakUp(BlockPos pos);

        Readout readout(Access access, Set<Face> closed);

        /** @return whether it holds nothing that could be lost */
        boolean empty();

        /** @return what takes part in a line, or null */
        default Device device() {
            return null;
        }

        /** @return what it gives to a line of heat on top of its device, or null */
        default Device second() {
            return null;
        }

        /** @return the highest temperature it can bring a heat line to, or 0 if it makes no heat */
        default int topCelsius() {
            return 0;
        }

        /** @return how it connects to shafts, or null */
        default Part part() {
            return null;
        }

        /** Makes the part here an engine or a load, if it is one. */
        default void drive(ShaftGrid shafts, BlockPos pos) {}

        /** @return what a pipe set this way sees in it */
        default Container beside(FaceMode mode, Container found) {
            return found;
        }

        /** @return what a pipe set this way, looking for this kind, sees in it */
        default Container beside(FaceMode mode, String cargo, Container found) {
            return beside(mode, found);
        }

        /** @return how large the tanks are now, in percent, for what a pipe brings */
        default BlockHost.Tanks forPipes() {
            return new BlockHost.Tanks(100, Set.of());
        }

        /** @return the tank buckets fill and empty, or null */
        default Tank bucketTank() {
            return null;
        }

        /** @return the temperature a heat line beside it must pass, or 0 if it takes no heat */
        default int neededCelsius() {
            return 0;
        }

        /** @return whether items moved between the slots and the block, which must be saved together */
        default boolean step(Step step) {
            return false;
        }
    }

    /** A block that cannot be understood, or whose addon is gone. It does nothing and keeps what it saved. */
    private record Off<S>(
            BlockKind kind,
            String type,
            SavedData untouched,
            Readout.State why,
            BiFunction<Access, Set<Face>, SavedData> blank,
            String reason)
            implements Body<S> {

        private Off(
                BlockKind kind,
                String type,
                SavedData untouched,
                Readout.State why,
                BiFunction<Access, Set<Face>, SavedData> blank) {
            this(kind, type, untouched, why, blank, null);
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            Readout off = Readout.simple(kind, type, access, closed, why, 0, 0, 0);
            return reason == null ? off : off.withReason(reason);
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            if (blank == null || access.owner() == null) {
                return untouched;
            }
            // A new block has nothing saved yet, but its owner must not be forgotten.
            return untouched == null ? blank.apply(access, closed) : MachineFormats.withAccess(untouched, access);
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), Optional.ofNullable(untouched), 0);
        }

        @Override
        public boolean empty() {
            return untouched == null;
        }
    }

    /** @param perDegree the joules for one degree if this is a heat pipe, otherwise 0 */
    private record CableBody<S>(String type, EnergyLines lines, BlockPos pos, Cable cable, long perDegree)
            implements Body<S> {

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            Line line = lines.lineAt(pos);
            if (line == null) {
                return shown(
                        Readout.simple(
                                BlockKind.LINE,
                                type,
                                access,
                                closed,
                                Readout.State.READY,
                                lines.share(pos),
                                cable.capacity(),
                                cable.watts()),
                        cable.capacity());
            }
            LineStatus status = lines.status(line);
            Readout.State state = stateOf(status);
            return shown(
                    Readout.simple(
                            BlockKind.LINE,
                            type,
                            access,
                            closed,
                            state,
                            status.stored(),
                            status.capacity(),
                            status.watts()),
                    status.capacity());
        }

        private Readout shown(Readout readout, long capacityPerDegree) {
            return perDegree == 0
                    ? readout
                    : readout.withCelsius((int) HeatLoad.celsius(readout.energy(), capacityPerDegree));
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return CableData.FORMAT.write(new CableData(lines.share(pos), closed, perDegree));
        }

        @Override
        public Removed<S> breakUp(BlockPos at) {
            return new Removed<>(List.of(), Optional.empty(), lines.breakCable(at));
        }

        @Override
        public boolean empty() {
            return lines.share(pos) == 0;
        }
    }

    private record BatteryBody<S>(String type, StoreType entry, Battery device) implements Body<S> {

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            return Readout.simple(
                    BlockKind.STORE,
                    type,
                    access,
                    closed,
                    Readout.State.READY,
                    device.energy(),
                    entry.capacity(),
                    entry.watts());
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return MachineFormats.BATTERY.write(new MachineBlock<>(type, access, closed, device.energy()));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), MachineItems.battery(type, device.breakUp()), 0);
        }

        @Override
        public boolean empty() {
            return device.energy() == 0;
        }
    }

    /**
     * @param share what its rule says, or null if it burns fuel
     * @param burner what says what it burns, or null for Hytale's fuel
     */
    private record GeneratorBody<S>(
            String type,
            SourceType entry,
            BlockHost<S> host,
            Generator device,
            GivenShare share,
            Burner burner,
            FuelTank fuel)
            implements Body<S> {

        @Override
        public Container beside(FaceMode mode, String cargo, Container found) {
            return fuel.beside(mode, cargo, found);
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            GeneratorData data = device.data();
            boolean full = data.energy() >= entry.capacity();
            if (share != null) {
                return shared(type, access, closed, full ? Readout.State.FULL : Readout.State.WORKING, share, entry)
                        .withEnergy(data.energy(), entry.capacity());
            }
            Readout.State state =
                    full ? Readout.State.FULL : data.burnMillis() > 0 ? Readout.State.BURNING : Readout.State.NO_FUEL;
            return fuel.shown()
                    .apply(slowed(
                            Readout.simple(
                                    BlockKind.SOURCE,
                                    type,
                                    access,
                                    closed,
                                    state,
                                    data.energy(),
                                    entry.capacity(),
                                    entry.watts()),
                            burner));
        }

        @Override
        public boolean step(Step step) {
            if (share == null) {
                return burn(device::step, host, burner, fuel.burn(), step);
            }
            share.step(step.millis());
            device.make(step.millis(), share.last());
            return false;
        }

        @Override
        public int topCelsius() {
            return entry.celsius();
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return MachineFormats.GENERATOR.write(new MachineBlock<>(type, access, closed, device.data()));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            Generator.Broken broken = device.breakUp();
            return new Removed<>(List.of(), MachineItems.generator(type, broken), broken.energyLost());
        }

        @Override
        public boolean empty() {
            return device.data().equals(new GeneratorData(0, 0, 0));
        }
    }

    /**
     * The liquid fuel a source holds beside its fuel slot.
     *
     * @param burn uses some of it and returns how long that burns, 0 if there is none that does
     */
    private record FuelTank(Tank tank, LongSupplier burn, UnaryOperator<Readout> shown) {

        /** A pipe fills it and never takes anything back out. */
        Container beside(FaceMode mode, String cargo, Container found) {
            if (tank.capacity() == 0 || !cargo.equals(ContentKind.LIQUIDS)) {
                return found;
            }
            return mode == FaceMode.PUSH ? tank : null;
        }
    }

    private FuelTank fuelTank(Generator fire) {
        Tank tank = fire.fuel();
        return new FuelTank(
                tank,
                () -> {
                    String liquid = tank.data().content();
                    return liquid == null ? 0 : fire.burnTank(lists.heatingValue(liquid));
                },
                readout -> tank.capacity() == 0 && tank.data().content() == null
                        ? readout
                        : readout.withTanks(List.of(line(true, ContentKind.LIQUIDS, tank.data(), tank.capacity()))));
    }

    /** @return whether it used up fuel */
    private static boolean burn(
            BiConsumer<Long, LongSupplier> fire, BlockHost<?> host, Burner burner, LongSupplier tank, Step step) {
        boolean[] tookFuel = {false};
        fire.accept(burner == null ? step.millis() : burner.step(step.millis()), () -> {
            long burn = burner != null ? burner.nextFuel() : tank.getAsLong();
            if (burner == null && burn == 0) {
                burn = host.useFuel();
            }
            tookFuel[0] |= burn > 0;
            return burn;
        });
        return tookFuel[0];
    }

    /** A rule that lets the fire burn nothing is why it gives nothing. */
    private static Readout slowed(Readout readout, Burner burner) {
        return burner == null || burner.last().thousandths() > 0
                ? readout
                : readout.withState(Readout.State.NOT_NOW)
                        .withReason(burner.last().reason());
    }

    /** A shaft, gear or gearbox. It has nothing to save. */
    private record PartBody<S>(BlockKind kind, String type, Part part) implements Body<S> {

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            return Readout.simple(kind, type, access, closed, Readout.State.READY, 0, 0, 0);
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return null;
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), Optional.empty(), 0);
        }

        @Override
        public boolean empty() {
            return true;
        }
    }

    /** A shaft that opens when its line stays overloaded, and then joins on one face only. */
    private static final class FuseBody<S> implements Body<S>, Fuse {

        private final String type;
        private final Part shaft;
        private final BlockHost<S> host;
        private FuseSave save;

        private FuseBody(String type, Part shaft, BlockHost<S> host, FuseSave save) {
            this.type = type;
            this.shaft = shaft;
            this.host = host;
            this.save = save;
        }

        @Override
        public Part part() {
            return save.kept() == null ? shaft : Part.end(save.kept());
        }

        @Override
        public void drive(ShaftGrid shafts, BlockPos pos) {
            host.look(save.kept() != null);
            if (save.kept() == null) {
                shafts.addFuse(pos, this);
            }
        }

        @Override
        public boolean loaded(BlockPos pos) {
            Ground ground = host.ground();
            return ground != null && ground.cell(pos) != null;
        }

        @Override
        public void open(Face kept, long load, long force) {
            save = new FuseSave(kept, load, force);
            host.look(true);
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            Readout readout = Readout.simple(BlockKind.FUSE, type, access, closed, Readout.State.READY, 0, 0, 0);
            // The load and force of the moment it opened, not those of the line it is on now.
            return save.kept() == null
                    ? readout
                    : readout.withTurning(
                            Readout.State.FUSE_OPEN, new Turning(0, save.force(), save.load(), List.of()));
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            if (save.kept() == null && access.owner() == null) {
                return null;
            }
            return FuseSave.FORMAT.write(new MachineBlock<>(type, access, closed, save));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), Optional.empty(), 0);
        }

        @Override
        public boolean empty() {
            return true;
        }
    }

    private record EngineBody<S>(
            String type,
            SourceType entry,
            Face facing,
            BlockHost<S> host,
            FuelEngine engine,
            Burner burner,
            FuelTank fuel)
            implements Body<S> {

        @Override
        public Container beside(FaceMode mode, String cargo, Container found) {
            return fuel.beside(mode, cargo, found);
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            GeneratorData data = engine.data();
            Readout.State state = data.energy() >= entry.capacity()
                    ? Readout.State.FULL
                    : data.burnMillis() > 0 ? Readout.State.BURNING : Readout.State.NO_FUEL;
            return fuel.shown()
                    .apply(slowed(
                            Readout.simple(
                                    BlockKind.SOURCE,
                                    type,
                                    access,
                                    closed,
                                    state,
                                    data.energy(),
                                    entry.capacity(),
                                    entry.watts()),
                            burner));
        }

        /** The shaft goes through it, so engines in a row work together. */
        @Override
        public Part part() {
            return Part.shaft(Part.Axis.of(facing));
        }

        @Override
        public void drive(ShaftGrid shafts, BlockPos pos) {
            shafts.addMotor(pos, entry.engine(facing), engine);
        }

        @Override
        public boolean step(Step step) {
            return burn(engine::step, host, burner, fuel.burn(), step);
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return MachineFormats.GENERATOR.write(new MachineBlock<>(type, access, closed, engine.data()));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            Generator.Broken broken = engine.breakUp();
            return new Removed<>(List.of(), MachineItems.generator(type, broken), broken.energyLost());
        }

        @Override
        public boolean empty() {
            return engine.data().equals(new GeneratorData(0, 0, 0));
        }
    }

    /** @param giving its state while its rule lets it give something */
    private static Readout shared(
            String type, Access access, Set<Face> closed, Readout.State giving, GivenShare share, SourceType entry) {
        Share now = share.last();
        Readout.State state = now.thousandths() > 0 ? giving : Readout.State.NOT_NOW;
        return Readout.simple(BlockKind.SOURCE, type, access, closed, state, 0, 0, now.part(entry.watts()))
                .withReason(now.reason());
    }

    /**
     * An engine whose rule, or the hand of a player, decides its force. It has no buffer.
     *
     * @param kept what it saved while it still burned fuel, so that changing its entry loses nothing
     */
    private record ShareEngineBody<S>(
            String type, SourceType entry, Face facing, GeneratorData kept, ShareMotor motor, GivenShare share)
            implements Body<S> {

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            return shared(type, access, closed, Readout.State.READY, share, entry);
        }

        @Override
        public Part part() {
            return Part.shaft(Part.Axis.of(facing));
        }

        @Override
        public void drive(ShaftGrid shafts, BlockPos pos) {
            shafts.addMotor(pos, entry.engine(facing), motor);
        }

        @Override
        public boolean step(Step step) {
            try {
                share.step(step.millis());
            } finally {
                // Also after an error, or a broken rule would leave it turning for ever.
                motor.share(share.last());
            }
            return false;
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return MachineFormats.GENERATOR.write(new MachineBlock<>(type, access, closed, kept));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            var broken = new Generator.Broken(kept.burnMillis(), kept.energy(), kept.fuel());
            return new Removed<>(List.of(), MachineItems.generator(type, broken), broken.energyLost());
        }

        @Override
        public boolean empty() {
            return kept.equals(new GeneratorData(0, 0, 0));
        }
    }

    private static final class ConverterBody<S> implements Body<S> {
        private final String type;
        private final ConverterType entry;
        /** The side of its shaft. The other sides connect to cables. */
        private final Face facing;

        private final Converter converter;
        /** What its rule says, or null if it has none. */
        private final AskedShare share;

        private boolean toShaft;

        private ConverterBody(String type, ConverterType entry, Face facing, ConverterSave saved, AskedShare share) {
            this.share = share;
            this.type = type;
            this.entry = entry;
            this.facing = facing;
            converter = new Converter(entry.capacity(), entry.force(), entry.kept(), saved.data());
            toShaft = saved.toShaft();
        }

        @Override
        public boolean step(Step step) {
            if (share == null) {
                return false;
            }
            converter.limit(0, step.millis());
            share.step(step.millis());
            if (share.last().equals(Share.FULL)) {
                converter.noLimit();
            } else {
                converter.limit(share.last().part(entry.watts()), step.millis());
            }
            return false;
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            Readout now = working(access, closed);
            return share == null || share.last().thousandths() > 0
                    ? now
                    : now.withState(Readout.State.NOT_NOW)
                            .withReason(share.last().reason());
        }

        private Readout working(Access access, Set<Face> closed) {
            return Readout.simple(
                            BlockKind.CONVERTER,
                            type,
                            access,
                            closed,
                            toShaft && converter.output().force() == 0 ? Readout.State.NO_POWER : Readout.State.READY,
                            converter.data().energy(),
                            entry.capacity(),
                            entry.watts())
                    .withMode(toShaft ? Readout.Mode.TO_SHAFT : Readout.Mode.TO_CABLE);
        }

        @Override
        public Device device() {
            return toShaft ? converter.input() : converter.supply();
        }

        @Override
        public Part part() {
            return Part.end(facing);
        }

        @Override
        public void drive(ShaftGrid shafts, BlockPos pos) {
            if (toShaft) {
                shafts.addMotor(pos, entry.engine(facing), converter.output());
            } else {
                shafts.addMachine(pos, entry.force(), converter.input());
            }
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return ConverterSave.FORMAT.write(
                    new MachineBlock<>(type, access, closed, new ConverterSave(toShaft, converter.data())));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), Optional.empty(), converter.data().energy());
        }

        @Override
        public boolean empty() {
            return converter.data().equals(new ConverterData(0, 0));
        }
    }

    private Contents contents(String kind, Tank tank, long capacity) {
        Optional<ContentKind> shown = lists.contentKinds().find(kind);
        TankData data = tank.data();
        return new Contents(
                kind,
                data.content(),
                data.amount(),
                capacity,
                shown.map(ContentKind::unit).orElse(""),
                shown.map(ContentKind::perUnit).orElse(1L));
    }

    /** Only its own gas is priced: anything else stays exactly as it was stored. */
    private Tank gasTank(ConverterType entry, TankData saved) {
        TankData data = entry.gas().equals(saved.content()) ? saved.priced(lists.energyValue(entry.gas())) : saved;
        return new Tank(ContentKind.GASES, entry.gasAmount(), data, entry.gas());
    }

    /** Takes heat from its line and turns its liquid into gas, one unit into one unit. */
    private final class BoilerBody implements Body<S> {
        private final String type;
        private final ConverterType entry;
        private final AskedShare share;
        private final Tank liquid;
        private final Tank gas;
        private long heated;
        /** Joules it may still take in this step, and the thousandths of one left over. */
        private long allowed;

        private long allowedRest;

        private final Device heating = new Device() {
            @Override
            public long demand() {
                if (!canMake()) {
                    return 0;
                }
                long units = Math.min(liquid.data().amount(), gas.room());
                long wanted = Math.max(0, units * cost() - heated);
                return Math.min(allowed, wanted);
            }

            @Override
            public void receive(long joules) {
                heated += joules;
                allowed -= joules;
            }

            @Override
            public int celsius() {
                return entry.celsius();
            }
        };

        private BoilerBody(String type, ConverterType entry, ConverterSave saved, AskedShare share) {
            this.type = type;
            this.entry = entry;
            this.share = share;
            liquid = new Tank(ContentKind.LIQUIDS, entry.liquidAmount(), saved.liquid(), entry.liquid());
            gas = gasTank(entry, saved.gas());
            heated = saved.heat();
        }

        /** @return the heat one unit of gas costs, or 0 if nothing says what it carries */
        private long cost() {
            return Math.ceilDiv(lists.energyValue(entry.gas()) * 1_000, entry.kept());
        }

        private boolean canMake() {
            return cost() > 0 && rightContents() && !lostValue();
        }

        private boolean rightContents() {
            return liquid.accepts(entry.liquid()) && gas.accepts(entry.gas());
        }

        /** Gas without a value spoils what is mixed into it, so no heat is paid into it. */
        private boolean lostValue() {
            return gas.data().amount() > 0 && gas.data().worth() == 0;
        }

        @Override
        public boolean step(Step step) {
            allowed = 0;
            long watts = entry.watts();
            if (share != null) {
                share.step(step.millis());
                watts = share.last().part(watts);
            }
            long thousandths = watts * step.millis() + allowedRest;
            allowed = thousandths / 1_000;
            allowedRest = thousandths % 1_000;
            long cost = cost();
            long worth = lists.energyValue(entry.gas());
            if (entry.gas().equals(gas.data().content())) {
                gas.price(worth);
            }
            if (!canMake()) {
                return false;
            }
            long units = Math.min(Math.min(heated / cost, liquid.data().amount()), gas.room());
            if (units > 0) {
                liquid.drain(units);
                gas.fill(entry.gas(), units, worth);
                heated -= units * cost;
            }
            return false;
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            Readout now = Readout.simple(
                            BlockKind.CONVERTER, type, access, closed, Readout.State.READY, heated, 0, entry.watts())
                    .withContents(contents(ContentKind.LIQUIDS, liquid, entry.liquidAmount()))
                    .withMade(contents(ContentKind.GASES, gas, entry.gasAmount()));
            String why = liquid.data().amount() == 0
                    ? "technicalcore.boiler.noWater"
                    : !liquid.accepts(entry.liquid())
                            ? "technicalcore.boiler.wrongLiquid"
                            : !gas.accepts(entry.gas())
                                    ? "technicalcore.boiler.wrongGas"
                                    : cost() == 0
                                            ? "technicalcore.boiler.noEnergy"
                                            : lostValue()
                                                    ? "technicalcore.boiler.noValue"
                                                    : gas.room() == 0
                                                            ? "technicalcore.boiler.full"
                                                            : share != null
                                                                            && share.last()
                                                                                            .thousandths()
                                                                                    == 0
                                                                    ? share.last()
                                                                            .reason()
                                                                    : null;
            return why == null ? now : now.withState(Readout.State.NOT_NOW).withReason(why);
        }

        @Override
        public int neededCelsius() {
            return entry.celsius();
        }

        @Override
        public Device device() {
            return heating;
        }

        @Override
        public Container beside(FaceMode mode, Container found) {
            return mode == FaceMode.PULL ? gas : liquid;
        }

        @Override
        public Tank bucketTank() {
            return liquid;
        }

        private ConverterSave saved() {
            return new ConverterSave(false, new ConverterData(0, 0), liquid.data(), gas.data(), heated, 0);
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return ConverterSave.FORMAT.write(new MachineBlock<>(type, access, closed, saved()));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), empty() ? Optional.empty() : MachineItems.converter(type, saved()), 0);
        }

        @Override
        public boolean empty() {
            return saved().equals(ConverterSave.NEW);
        }
    }

    /** Turns a shaft with the energy of its gas. */
    private final class SteamEngineBody implements Body<S> {
        private final String type;
        private final ConverterType entry;
        private final Face facing;
        private final AskedShare share;
        private final Converter converter;
        private final Tank gas;
        /** Energy of gas already used up that the buffer had no room for yet. */
        private long opened;

        private SteamEngineBody(String type, ConverterType entry, Face facing, ConverterSave saved, AskedShare share) {
            this.type = type;
            this.entry = entry;
            this.facing = facing;
            this.share = share;
            converter = new Converter(entry.capacity(), entry.force(), entry.kept(), saved.data());
            gas = gasTank(entry, saved.gas());
            opened = saved.opened();
        }

        @Override
        public boolean step(Step step) {
            converter.limit(0, step.millis());
            long watts = Math.ceilDiv(entry.watts() * 1_000, entry.kept());
            if (share != null) {
                share.step(step.millis());
                watts = share.last().part(watts);
            }
            converter.limit(watts, step.millis());
            long wanted = converter.input().demand();
            long worth = lists.energyValue(entry.gas());
            if (entry.gas().equals(gas.data().content())) {
                gas.price(worth);
            }
            if (opened < wanted && worth > 0 && entry.gas().equals(gas.data().content())) {
                long units = Math.min(
                        Math.ceilDiv(wanted - opened, worth), gas.data().amount());
                // What it was stored with, read before the drain empties the tank.
                long held = gas.data().worth();
                gas.drain(units);
                opened += units * held;
            }
            long given = Math.min(wanted, opened);
            converter.input().receive(given);
            opened -= given;
            return false;
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            Readout now = Readout.simple(
                            BlockKind.CONVERTER,
                            type,
                            access,
                            closed,
                            converter.output().force() == 0 ? Readout.State.NO_POWER : Readout.State.READY,
                            converter.data().energy(),
                            entry.capacity(),
                            entry.watts())
                    .withContents(contents(ContentKind.GASES, gas, entry.gasAmount()));
            if (share != null && share.last().thousandths() == 0) {
                return now.withState(Readout.State.NOT_NOW)
                        .withReason(share.last().reason());
            }
            if (!gas.accepts(entry.gas())) {
                return now.withState(Readout.State.NOT_NOW).withReason("technicalcore.engine.wrongContent");
            }
            String why = lists.energyValue(entry.gas()) == 0
                    ? "technicalcore.engine.noEnergy"
                    : gas.data().amount() > 0 && gas.data().worth() == 0 ? "technicalcore.engine.noValue" : null;
            if (why != null) {
                return now.withState(Readout.State.NOT_NOW).withReason(why);
            }
            return gas.data().amount() == 0 && opened == 0 && converter.output().force() == 0
                    ? now.withState(Readout.State.NOT_NOW).withReason("technicalcore.engine.noSteam")
                    : now;
        }

        @Override
        public Part part() {
            return Part.end(facing);
        }

        @Override
        public void drive(ShaftGrid shafts, BlockPos pos) {
            shafts.addMotor(pos, entry.engine(facing), converter.output());
        }

        @Override
        public Container beside(FaceMode mode, Container found) {
            return mode == FaceMode.PULL ? found : gas;
        }

        private ConverterSave saved() {
            return new ConverterSave(false, converter.data(), TankData.EMPTY, gas.data(), 0, opened);
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return ConverterSave.FORMAT.write(new MachineBlock<>(type, access, closed, saved()));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            boolean holds = gas.data().amount() > 0 || opened > 0;
            return new Removed<>(
                    List.of(),
                    holds
                            ? MachineItems.converter(
                                    type,
                                    new ConverterSave(
                                            false, new ConverterData(0, 0), TankData.EMPTY, gas.data(), 0, opened))
                            : Optional.empty(),
                    converter.data().energy());
        }

        @Override
        public boolean empty() {
            return saved().equals(ConverterSave.NEW);
        }
    }
    /** Uses the power of its lines for what the addon does with it. */
    private final class UserBody implements Body<S> {
        private final BlockPos pos;
        private final String type;
        private final UserType entry;
        private final BlockHost<S> host;
        private final RuleCalls calls = new RuleCalls(nanos);
        /** Joules taken that the rule was not told of yet. */
        private long untold;

        private long wanted;
        /** Joules its power lets it take in this step. */
        private long allowed;

        private long allowedRest;
        private int untilNext;

        private final Device taking = new Device() {
            @Override
            public long demand() {
                return Math.min(wanted, allowed);
            }

            @Override
            public void receive(long joules) {
                wanted -= joules;
                allowed -= joules;
                untold += joules;
            }
        };

        private UserBody(BlockPos pos, String type, UserType entry, long untold, BlockHost<S> host) {
            this.pos = pos;
            this.type = type;
            this.entry = entry;
            this.untold = untold;
            this.host = host;
        }

        @Override
        public boolean step(Step step) {
            // Nothing first, so that a rule that breaks leaves it taking nothing.
            allowed = 0;
            untilNext -= step.millis();
            if (untilNext <= 0) {
                ask();
                untilNext = CONVERTER_MILLIS;
            }
            long thousandths = entry.watts() * step.millis() + allowedRest;
            allowed = thousandths / 1_000;
            allowedRest = thousandths % 1_000;
            return false;
        }

        private void ask() {
            BlockView view = view(pos, host);
            try {
                long told = untold;
                if (told > 0) {
                    untold = 0;
                    calls.ask(() -> {
                        entry.rule().got(told, view);
                        return true;
                    });
                    remember(pos, view);
                }
                long want = calls.ask(() -> entry.rule().wants(view));
                long most = entry.watts() * CONVERTER_MILLIS / 1_000;
                if (want < 0 || want > most) {
                    throw new DomainException("It may want 0 to " + most + " J, not " + want);
                }
                remember(pos, view);
                wanted = want;
            } finally {
                CallSurroundings.end(view);
            }
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            return Readout.simple(BlockKind.USER, type, access, closed, Readout.State.READY, 0, 0, entry.watts());
        }

        @Override
        public Device device() {
            return taking;
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return MachineFormats.BATTERY.write(new MachineBlock<>(type, access, closed, untold));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), Optional.empty(), untold);
        }

        @Override
        public boolean empty() {
            return untold == 0;
        }
    }

    /** Takes power from one line and gives it to another: heat pipes, or lines of another kind. */
    private static final class HeaterBody<S> implements Body<S> {
        private final String type;
        private final ConverterType entry;
        private final Converter converter;
        private final Device given;
        /** What its rule says, or null if it has none. */
        private final AskedShare share;
        /** Steps in a row in which it wanted power and got none; two mean it has no power. */
        private int dry;

        private final Device taking = new Device() {
            @Override
            public long demand() {
                return converter.input().demand();
            }

            @Override
            public void receive(long joules) {
                dry = 0;
                converter.input().receive(joules);
            }
        };

        private HeaterBody(String type, ConverterType entry, ConverterData saved, AskedShare share) {
            this.type = type;
            this.entry = entry;
            this.share = share;
            converter = new Converter(entry.capacity(), entry.force(), entry.kept(), saved);
            given = entry.to() == null ? converter.warming(entry.celsius()) : converter.supply();
        }

        @Override
        public boolean step(Step step) {
            // Nothing first, so that a rule that breaks leaves it taking nothing.
            converter.limit(0, step.millis());
            long watts = entry.watts();
            if (share != null) {
                share.step(step.millis());
                watts = share.last().part(watts);
            }
            converter.limit(watts, step.millis());
            dry = converter.input().demand() > 0 ? Math.min(2, dry + 1) : 0;
            return false;
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            Readout now = Readout.simple(
                    BlockKind.CONVERTER,
                    type,
                    access,
                    closed,
                    Readout.State.READY,
                    converter.data().energy(),
                    entry.capacity(),
                    entry.watts());
            if (dry >= 2) {
                return now.withState(Readout.State.NO_POWER);
            }
            return share == null || share.last().thousandths() > 0
                    ? now
                    : now.withState(Readout.State.NOT_NOW)
                            .withReason(share.last().reason());
        }

        @Override
        public Device device() {
            return taking;
        }

        @Override
        public Device second() {
            return given;
        }

        @Override
        public int topCelsius() {
            return entry.celsius();
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return ConverterSave.FORMAT.write(
                    new MachineBlock<>(type, access, closed, new ConverterSave(false, converter.data())));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), Optional.empty(), converter.data().energy());
        }

        @Override
        public boolean empty() {
            return converter.data().equals(new ConverterData(0, 0));
        }
    }

    private static final class PipeBody<S> implements Body<S> {
        private final String type;
        private final PipeType entry;
        private PipeSave save;

        private PipeBody(String type, PipeType entry, PipeSave save) {
            this.type = type;
            this.entry = entry;
            this.save = save;
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            return Readout.simple(BlockKind.PIPE, type, access, closed, Readout.State.READY, 0, 0, 0)
                    .withPipe(save.faces());
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return PipeSave.FORMAT.write(new MachineBlock<>(type, access, closed, save));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), Optional.empty(), 0);
        }

        @Override
        public boolean empty() {
            return true;
        }
    }

    private Contents contents(String kind, TankData data, long capacity) {
        Optional<ContentKind> shown = lists.contentKinds().find(kind);
        return new Contents(
                kind,
                data.content(),
                data.amount(),
                capacity,
                shown.map(ContentKind::unit).orElse(""),
                shown.map(ContentKind::perUnit).orElse(1L));
    }

    private TankLine line(boolean input, String kind, TankData data, long capacity) {
        return new TankLine(input, contents(kind, data, capacity));
    }

    private final class TankBody implements Body<S> {
        private final String type;
        private final TankType entry;
        private final Tank tank;

        private TankBody(String type, TankType entry, Tank tank) {
            this.type = type;
            this.entry = entry;
            this.tank = tank;
        }

        @Override
        public Container beside(FaceMode mode, Container found) {
            return tank;
        }

        @Override
        public Tank bucketTank() {
            return tank;
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            return Readout.simple(BlockKind.TANK, type, access, closed, Readout.State.READY, 0, 0, 0)
                    .withContents(contents(tank.cargo(), tank.data(), entry.amount()));
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return TankData.FORMAT.write(new MachineBlock<>(type, access, closed, tank.data()));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), MachineItems.tank(type, tank.data()), 0);
        }

        @Override
        public boolean empty() {
            return tank.data().equals(TankData.EMPTY);
        }
    }

    private long ticks;
    private long bigTankLayoutChanges;
    private boolean steppingPipes;

    private static final String BIG_TANK_ASSET = "TechnicalCore_Big_Tank";
    private static final String CASING_ASSET = "TechnicalCore_Big_Tank_Casing";
    private static final Pattern BIG_TANK_SHAPE = new Pattern(List.of(
            casingAt(1, 0, 0),
            casingAt(0, 0, 1),
            casingAt(1, 0, 1),
            casingAt(0, 1, 0),
            casingAt(1, 1, 0),
            casingAt(0, 1, 1),
            casingAt(1, 1, 1)));
    private static final SaveFormat<MachineBlock<Integer>> CASING_SAVE =
            MachineFormats.unreleased(List.of(), (data, values) -> {}, values -> 0);
    private static final BigTankSave EMPTY_BIG_TANK = new BigTankSave(TankData.EMPTY, 0);

    private static net.ofatech.technicalcore.domain.structure.Part casingAt(int right, int up, int back) {
        return new net.ofatech.technicalcore.domain.structure.Part(new Offset(right, up, back), Set.of(CASING_ASSET));
    }

    private static Face bigTankFacing(Block<?> main) {
        return main.facing == null ? Face.WEST : main.facing;
    }

    private final class BigTankBody implements Body<S> {
        private final BlockPos pos;
        private final String type;
        private final Tank tank;
        private long since;
        private Check pipeShape;
        private long shapeTick;
        private long shapeLayout;
        private long shapeClaims;

        private BigTankBody(BlockPos pos, String type, BigTankSave saved, long ordinaryCapacity) {
            this.pos = pos;
            this.type = type;
            this.since = saved.completed();
            long capacity = Math.min(ordinaryCapacity, TankData.MOST / 8) * 8;
            tank = saved.tank(capacity, lists::energyValue, liquid -> mayFill());
            holdings.seen(since);
        }

        private Check shape() {
            Block<S> main = blocks.get(pos);
            Ground ground = main.host.ground();
            if (ground == null) {
                return new Check(Check.State.CANNOT_TELL, Set.of(), List.of(), List.of(pos));
            }
            PlayerId owner = main.access.owner();
            Site site = site(ground, owner, pos, since);
            return BIG_TANK_SHAPE.check(pos, bigTankFacing(main), new Site() {
                @Override
                public Cell cell(BlockPos at) {
                    Cell cell = site.cell(at);
                    if (cell == null || !CASING_ASSET.equals(cell.block())) {
                        return cell;
                    }
                    Block<S> casing = blocks.get(at);
                    if (casing == null) {
                        return null;
                    }
                    return casing.body instanceof TankCasing<?> && owner != null && owner.equals(casing.access.owner())
                            ? cell
                            : new Cell(Pattern.AIR, at, Set.of(at));
                }

                @Override
                public boolean taken(BlockPos at) {
                    return site.taken(at);
                }

                @Override
                public Land land(BlockPos at) {
                    return site.land(at);
                }
            });
        }

        @Override
        public boolean step(Step step) {
            long before = since;
            Check checked = shape();
            settle(checked);
            var ground = blocks.get(pos).host.ground();
            shapeClaims = ground == null ? 0 : ground.claimChanges();
            shapeLayout = bigTankLayoutChanges;
            shapeTick = ticks;
            pipeShape = checked;
            return before != since;
        }

        private boolean mayFill() {
            if (!steppingPipes) {
                return shape().state() == Check.State.COMPLETE;
            }
            // During this pipe pass, refuse changed layouts and recheck parts that another main may have claimed.
            return pipeShape != null
                    && shapeTick == ticks
                    && shapeLayout == bigTankLayoutChanges
                    && pipeShape.state() == Check.State.COMPLETE
                    && shapeClaims == blocks.get(pos).host.ground().claimChanges()
                    && pipeShape.positions().stream().noneMatch(at -> holdings.taken(at, pos, since));
        }

        private void settle(Check checked) {
            since = holdings.settle(pos, since, checked, System.currentTimeMillis());
        }

        @Override
        public Container beside(FaceMode mode, Container found) {
            return tank;
        }

        @Override
        public Tank bucketTank() {
            return tank;
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            Check shape = shape();
            String reason = switch (shape.state()) {
                case COMPLETE -> "";
                case NOT_COMPLETE -> "technicalcore.ui.bigTankIncomplete";
                case CANNOT_TELL -> "technicalcore.ui.bigTankUnknown";
            };
            return Readout.simple(
                            BlockKind.BIG_TANK,
                            type,
                            access,
                            closed,
                            shape.state() == Check.State.COMPLETE ? Readout.State.READY : Readout.State.IDLE,
                            0,
                            0,
                            0)
                    .withReason(reason)
                    .withContents(contents(tank.cargo(), tank.data(), tank.capacity()))
                    .withWrong(shape.wrong());
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return BigTankSave.FORMAT.write(
                    new MachineBlock<>(type, access, closed, new BigTankSave(tank.data(), since)));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), MachineItems.bigTank(type, tank.data()), 0);
        }

        @Override
        public boolean empty() {
            return tank.data().amount() == 0;
        }
    }

    private record TankCasing<S>(String type) implements Body<S> {
        @Override
        public Container beside(FaceMode mode, Container found) {
            return null;
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return CASING_SAVE.write(new MachineBlock<>(type, access, 0));
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            return Readout.simple(BlockKind.BIG_TANK_CASING, type, access, closed, Readout.State.READY, 0, 0, 0);
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), Optional.empty(), 0);
        }

        @Override
        public boolean empty() {
            return true;
        }
    }

    /** See {@code MachineBody.hold}. */
    private static final int HOLD_MILLIS = 60_000;

    /** Its {@code entry} is null if the addon is gone. */
    private final class MachineBody implements Body<S> {
        /** Why a listed recipe with its ingredients does not run while nothing else can, as a text key, or empty. */
        private String blocked = "";
        /** Why the best recipe has no room, if waiting does not look like a full output. */
        private String crowded = "";

        /** Why a job waits for a tank, as a text key, or empty. */
        private String waits = "";

        /**
         * What pipes were told, kept for the tick because every question looks at every recipe. It is dropped as soon
         * as anything saved changes: tanks, jobs or upgrades.
         */
        private long answeredTick;

        private long answeredChanges;

        private MachineData<S> answeredData;
        private BlockHost.Tanks toldPipes;
        private final Map<List<Object>, List<RecipeType>> wanted = new HashMap<>();

        /** Items and millilitres in the outputs after the last step, to tell when something was taken out. */
        private long stored;

        /**
         * How much longer nothing starts instead of the best recipe, which waits for room.
         *
         * <p>shortcut: an output emptied less than once a minute may never make room for it; keep the hold longer if
         * that happens in real setups.
         */
        private int hold;

        /** Calls the code of its rule, apart from the share. */
        private final RuleCalls calls = new RuleCalls(nanos);
        /** How much its rule lets jobs go on, or null without a rule that was asked yet. */
        private AskedShare allowed;
        /** The last answer to what comes next, or null. */
        private Next answer;
        /** What the answer was given for. */
        private List<Object> answeredFor;

        /** The most heat each job takes in this step, on a machine that runs on heat. */
        private long heatStep;
        /** Heat all jobs together may still take in this step, however many pipes offer it. */
        private long heatAllowed;
        /** Whether heat went into a job since the last step. */
        private boolean heated;
        /** Whether no line took all the heat of the last delivery. */
        private boolean heatLost;
        /** The temperature a waiting job needs more than, or 0. */
        private int cold;

        private Readout.Missing missing;
        /** Why its run setting keeps it still, as a text key, or empty. */
        private String stopped = "";

        /** The kept answers about its switch, asked again at these times or when the game says something changed. */
        private Site.Land heardLand;

        private Signal heard;
        private long landAt;
        private long heardAt;
        private long heardClaims;
        private long heardChanges;

        private void wire(BlockPos pos, Block<S> block, BlockPos source) {
            machine.wire(machine.data().wiring().from(source));
            forgetSignal();
            save(pos, block);
        }

        private void wire(BlockPos pos, Block<S> block, String frequency) {
            machine.wire(machine.data().wiring().fromFrequency(frequency));
            forgetSignal();
            save(pos, block);
        }

        private void forgetSignal() {
            heard = null;
            heardLand = null;
        }

        private String stoppedNow() {
            Run run = machine.data().wiring().run();
            if (run == Run.ALWAYS) {
                return "";
            }
            if (run == Run.NEVER) {
                return "technicalcore.signal.never";
            }
            Signal signal = signal();
            if (signal == Signal.UNKNOWN) {
                Wiring wiring = machine.data().wiring();
                return wiring.source() == null && wiring.frequency() == null
                        ? "technicalcore.signal.none"
                        : "technicalcore.signal.unknown";
            }
            return (signal == Signal.ON) == (run == Run.WITH_SIGNAL) ? "" : "technicalcore.signal.waits";
        }

        private Signal signal() {
            Wiring wiring = machine.data().wiring();
            if (wiring.isFrequency()) {
                return signalFrequency(wiring.frequency());
            }
            BlockPos offset = wiring.source();
            Ground ground = host.ground();
            PlayerId owner = blocks.get(pos).access.owner();
            if (offset == null || ground == null || owner == null || !ground.claimsReadable()) {
                forgetSignal();
                return Signal.UNKNOWN;
            }
            BlockPos source = new BlockPos(pos.x() + offset.x(), pos.y() + offset.y(), pos.z() + offset.z());
            if (!inReach(pos, source) || !mayListen(source, owner)) {
                forgetSignal();
                return Signal.UNKNOWN;
            }
            long claims = ground.claimChanges();
            if (heardLand == null || claims != heardClaims || clock >= landAt) {
                // The first wait is shorter by a different amount for each block, so they do not all ask together.
                landAt = clock + (heardLand == null ? 1 + Math.floorMod(pos.hashCode(), CHECK_MILLIS) : CHECK_MILLIS);
                heardClaims = claims;
                heardLand = ground.use(owner, source);
            }
            if (heardLand != Site.Land.ALLOWED) {
                heard = null;
                return Signal.UNKNOWN;
            }
            Block<S> signal = sensors.get(source);
            if (signal != null) {
                heard = null;
                return signal.stoppedBy == null ? ((StockBody) signal.body).said : Signal.UNKNOWN;
            }
            long changed = ground.changes(source);
            if (heard == null || changed != heardChanges || clock >= heardAt) {
                heardAt = clock + (heard == null ? 1 + Math.floorMod(pos.hashCode(), CHECK_MILLIS) : CHECK_MILLIS);
                heardChanges = changed;
                heard = signalAt(source, ground);
            }
            return heard;
        }

        /** The signal on a ControlCore frequency: the on/off of its loaded senders in this world, or can't tell. */
        private Signal signalFrequency(String frequency) {
            Ground ground = host.ground();
            PlayerId owner = blocks.get(pos).access.owner();
            Frequency tuned = frequencies().find(frequency).orElse(null);
            if (ground == null || owner == null || !allowsFrequency(tuned, owner)) {
                return Signal.UNKNOWN;
            }
            Signal heard = Signal.UNKNOWN;
            for (BlockPos senderPos : sendersByFrequency.getOrDefault(frequency, Set.of())) {
                Block<S> sender = blocks.get(senderPos);
                if (sender == null || !allowsFrequency(tuned, sender.access.owner())) {
                    continue;
                }
                Signal signal = PlacedBlocks.this.signal(senderPos);
                if (signal == Signal.ON) {
                    return Signal.ON;
                }
                if (signal == Signal.OFF) {
                    heard = Signal.OFF;
                }
            }
            return heard;
        }

        /** When this structure was completed, saved; 0 while it is not. */
        private long since;
        /** Null until looked at. */
        private Check.State structure;

        private long lookAt;
        private long changes;
        private long countAt;
        private long seen;
        private List<Wrong> wrong = List.of();

        private int untilNext;
        private int untilFinish;
        /** Why its rule holds a finished job, as a text key, or empty. */
        private String held = "";

        /** Its entry has no tank for something saved, so it is treated like a machine without its entry. */
        private boolean misfit;

        private final BlockPos pos;
        private final String type;
        private final BlockHost<S> host;
        private final MachineType entry;
        private final Machine<S> machine;
        private final Face facing;
        /** Whether a shaft can drive this machine directly, besides electricity. */
        private final boolean rotation;

        private MachineState state = MachineState.IDLE;

        private MachineBody(
                BlockPos pos, String type, BlockHost<S> host, Face facing, MachineType entry, Machine<S> machine) {
            this.pos = pos;
            this.type = type;
            this.host = host;
            this.facing = facing;
            this.entry = entry;
            this.machine = machine;
            this.rotation = entry != null && entry.isRotation();
        }

        @Override
        public Device device() {
            return entry != null && heats() ? heating : machine;
        }

        /** A gear-driven machine takes shaft power on both ends of its axis; other machines are not on a shaft at all. */
        @Override
        public Part part() {
            return rotation ? Part.shaft(Part.Axis.of(facing)) : null;
        }

        /** A gear-driven machine is a load on its shaft line; the force it needs per turn. */
        @Override
        public void drive(ShaftGrid shafts, BlockPos pos) {
            if (rotation) {
                shafts.addMachine(pos, entry.rotationForce(), machine);
            }
        }

        @Override
        public Device second() {
            return entry == null || heats() ? null : giving;
        }

        private boolean heats() {
            return PowerKind.HEAT.equals(entry.power());
        }

        /** Takes heat for its jobs, and gives theirs back into the same pipes. */
        private final Device heating = new Device() {
            @Override
            public long demand() {
                return Math.min(heatAllowed, machine.heatWanted(heatStep));
            }

            @Override
            public void receive(long joules) {
                if (joules > 0) {
                    machine.heat(joules, heatStep, dice);
                    heatAllowed -= joules;
                    heated = true;
                }
            }

            @Override
            public int celsius() {
                return Math.max(HeatLoad.AIR, machine.heatNeeded());
            }

            @Override
            public long offer() {
                return machine.heatOwed();
            }

            @Override
            public void take(long joules) {
                machine.takeHeat(joules);
            }

            @Override
            public int offerCelsius() {
                return machine.heatCelsius();
            }
        };

        /** Gives off the heat of the jobs of a machine that runs on other power. */
        private final Device giving = new Device() {
            @Override
            public long offer() {
                return machine.heatOwed();
            }

            @Override
            public void take(long joules) {
                machine.takeHeat(joules);
            }

            @Override
            public int offerCelsius() {
                return machine.heatCelsius();
            }
        };

        @Override
        public int neededCelsius() {
            return cold;
        }

        /** What an idle machine saw when it last found nothing to do. While all of it holds, it does nothing. */
        private record Sleep(Object data, long changes, Object items, long until) {}

        private Sleep sleep;

        private boolean asleep() {
            return sleep != null
                    && clock < sleep.until()
                    && sleep.data() == machine.data()
                    && sleep.changes() == lists.changes()
                    && sleep.items().equals(host.itemsNow());
        }

        /** A rule may answer otherwise at any time, so its machine never sleeps. */
        private Sleep fallAsleep(MachineRule rule) {
            if (rule != null
                    || entry == null
                    || misfit
                    || state != MachineState.IDLE
                    || !machine.data().jobs().isEmpty()
                    || machine.heatOwed() > 0
                    || hold > 0
                    || !blocked.isEmpty()
                    || !waits.isEmpty()) {
                return null;
            }
            Object items = host.itemsNow();
            // Those that fell asleep together do not all wake in one step.
            long until = clock + SLEEP_MILLIS - Math.floorMod(pos.hashCode(), COUNT_MILLIS);
            return items == null ? null : new Sleep(machine.data(), lists.changes(), items, until);
        }

        /**
         * @param quiet it is paused or asleep, so the counts are only read once in a while
         * @return whether what is saved changed
         */
        private boolean look(boolean quiet) {
            if (entry == null || entry.shape().isEmpty()) {
                return false;
            }
            boolean due = structure == null || clock >= lookAt;
            if (!due && quiet && clock < countAt) {
                return false;
            }
            Ground ground = host.ground();
            long counted = ground == null ? 0 : changes(ground);
            long wide = ground == null ? 0 : ground.claimChanges() + holdings.changes();
            if (wide != seen) {
                seen = wide;
                // Every structure sees these at once, so their checks are spread. A quiet one's turn already is.
                int wait = quiet ? 0 : Math.floorMod(pos.hashCode(), COUNT_MILLIS);
                lookAt = Math.min(lookAt, clock + wait);
                due |= quiet;
            } // The first turns are short by a different amount for each block, which spreads many of them over the
            // steps.
            countAt = clock + (structure == null ? 1 + Math.floorMod(pos.hashCode(), COUNT_MILLIS) : COUNT_MILLIS);
            if (!due && clock < lookAt && counted == changes) {
                return false;
            }
            changes = counted;
            lookAt = clock + (structure == null ? 1 + Math.floorMod(pos.hashCode(), CHECK_MILLIS) : CHECK_MILLIS);
            Block<S> self = blocks.get(pos);
            Check check = ground == null
                    ? new Check(Check.State.CANNOT_TELL, Set.of(), List.of(), List.of())
                    : entry.shape().get().check(pos, self.facing, site(ground, self.access.owner(), pos, since));
            wrong = check.wrong();
            long before = since;
            since = holdings.settle(pos, since, check, System.currentTimeMillis());
            if (structure != check.state()) {
                structure = check.state();
                sleep = null;
            }
            return since != before;
        }

        /** The corners of the box a pattern can reach, which touch every chunk section of it. */
        private long changes(Ground ground) {
            long sum = 0;
            for (int corner = 0; corner < 8; corner++) {
                sum += ground.changes(new BlockPos(
                        pos.x() + ((corner & 1) == 0 ? -Pattern.REACH : Pattern.REACH),
                        pos.y() + ((corner & 2) == 0 ? -Pattern.REACH : Pattern.REACH),
                        pos.z() + ((corner & 4) == 0 ? -Pattern.REACH : Pattern.REACH)));
            }
            return sum;
        }

        private boolean unbuilt() {
            return structure != null && structure != Check.State.COMPLETE;
        }

        private boolean paused() {
            return unbuilt() || !stopped.isEmpty();
        }

        @Override
        public boolean step(Step step) {
            boolean sleeping = asleep();
            if (!sleeping && sleep != null) {
                // It may start work now, so no older answer will do.
                sleep = null;
                lookAt = clock;
            }
            String stoppedBefore = stopped;
            stopped = stoppedNow();
            if (!stoppedBefore.isEmpty() && stopped.isEmpty()) {
                // It may start work now, so no older answer about its structure will do.
                sleep = null;
                lookAt = clock;
            }
            boolean completed = look(sleeping || paused());
            machine.pause(paused());
            if (paused()) {
                state = MachineState.IDLE;
                waits = !unbuilt()
                        ? stopped
                        : structure == Check.State.CANNOT_TELL
                                ? "technicalcore.structure.unknown"
                                : "technicalcore.structure.incomplete";
                heatAllowed = 0;
                return completed;
            }
            if (sleeping && sleep != null) {
                return completed;
            }
            if (entry != null) {
                // What was given off a step ago has had its chance.
                heatLost |= machine.loseHeat() > 0;
                cold = 0;
                missing = null;
            }
            if (entry != null) {
                machine.resize(capacity());
            }
            MachineRule rule = entry == null ? null : entry.rule().orElse(null);
            Share going = Share.FULL;
            if (rule != null) {
                if (allowed == null) {
                    allowed = new AskedShare(
                            view -> {
                                Share given = Objects.requireNonNull(
                                        rule.share(machineView(view)), "The answer of the addon");
                                remember(pos, view);
                                return given;
                            },
                            () -> view(pos, host),
                            CONVERTER_MILLIS,
                            nanos);
                }
                allowed.step(step.millis());
                going = allowed.last();
            }
            long joules = entry == null ? 0 : step.joules(going.part(watts()));
            heatStep = joules;
            if (joules == 0 && going.thousandths() > 0) {
                return completed;
            }
            hold = stored() < stored ? HOLD_MILLIS : Math.max(0, hold - step.millis());
            int most = Math.clamp(
                    entry.tier(machine.data().tier()).jobs() + change(UpgradeType.JOBS), 1, MachineType.Tier.MAX_JOBS);
            int before = machine.data().jobs().size();
            crowded = "";
            Recipe<S> next = before < most && going.thousandths() > 0
                    ? priced(rule == null ? recipe() : ruled(rule, step.millis()))
                    : null;
            untilFinish = Math.max(0, untilFinish - step.millis());
            boolean asking = untilFinish == 0;
            if (asking) {
                held = "";
            }
            UnaryOperator<Job<S>> finish = rule == null ? null : job -> asking ? finish(rule, job) : null;
            long unfinished = unfinished();
            Counting slots = new Counting(host.slots());
            long waiting = waiting();
            MachineTanks tanks = tanks();
            int started;
            try {
                state = machine.step(next, slots, tanks, joules, most, dice, finish);
            } finally {
                // Also when a later delivery throws: what was done before it happened.
                started = machine.data().jobs().size() + slots.delivered - before;
                for (int i = 0; i < started; i++) {
                    happened.add(new JobStarted(address(pos), type));
                }
                for (int i = 0; i < slots.delivered; i++) {
                    happened.add(new JobFinished(address(pos), type));
                }
                stored = stored();
            }
            waits = waits(tanks, next);
            if (waits.isEmpty() && state == MachineState.OUTPUT_FULL) {
                waits = crowded;
            }
            if (!held.isEmpty() && asking) {
                untilFinish = CONVERTER_MILLIS;
            }
            if (going.thousandths() == 0) {
                waits = going.reason();
                state = state == MachineState.NO_POWER ? MachineState.IDLE : state;
            } else if (waits.isEmpty()) {
                waits = held;
            }
            if (heats() && state == MachineState.NO_POWER) {
                int needed = machine.heatNeeded();
                Integer beside = celsiusBeside(pos);
                if (heated) {
                    state = MachineState.WORKING;
                } else if (beside == null && waits.isEmpty()) {
                    waits = "technicalcore.boiler.noHeat";
                } else if (needed > 0 && beside <= needed && waits.isEmpty()) {
                    cold = needed;
                    waits = "technicalcore.machine.tooCold";
                }
            }
            // A machine with a rule takes what its rule says, which nobody else can tell.
            if (rule == null
                    && next == null
                    && waits.isEmpty()
                    && state == MachineState.IDLE
                    && machine.data().jobs().isEmpty()
                    && !host.items().isEmpty()) {
                missing = lacked();
                waits = missing == null ? "" : "technicalcore.machine.missingIngredient";
            }
            heated = false;
            heatAllowed = heats() ? machine.heatWanted(heatStep) : 0;
            if (started > 0) {
                answer = null;
            }
            if (state == MachineState.FINISHED) {
                heatLost = false;
            }
            sleep = fallAsleep(rule);
            // A job that is done but cannot be delivered has been rolled, so it is saved at once.
            return completed || started > 0 || slots.delivered > 0 || waiting() > waiting || unfinished() < unfinished;
        }

        /** @return how many jobs its rule has not had its say on */
        private long unfinished() {
            return machine.data().jobs().stream().filter(job -> !job.finished()).count();
        }

        private MachineView machineView(BlockView view) {
            return new MachineView(view, lines(machine.data()));
        }

        /** The recipe its rule says comes next. */
        private Recipe<S> ruled(MachineRule rule, int millis) {
            untilNext -= millis;
            List<Object> now =
                    List.of(machine.data().tanks(), machine.data().upgrades(), host.items(), lists.changes());
            if (answer == null || untilNext <= 0 || !now.equals(answeredFor)) {
                BlockView view = view(pos, host);
                answer = null;
                try {
                    answer = calls.ask(() -> rule.next(machineView(view)));
                } finally {
                    CallSurroundings.end(view);
                }
                remember(pos, view);
                answeredFor = now;
                untilNext = CONVERTER_MILLIS;
            }
            if (answer == Next.usual()) {
                return recipe();
            }
            blocked = answer.reason();
            RecipeType job = answer.job();
            if (job == null) {
                return null;
            }
            Recipe<S> found = offer(type, job, new Recipe.Rank(0, 0, type));
            if (found == null) {
                return null;
            }
            if (!host.slots().couldFit(found.results())) {
                blocked = "technicalcore.machine.tooBig";
                return null;
            }
            blocked = "";
            return found;
        }

        /**
         * @return the job this recipe would start now, or null. {@link #blocked} says why if its ingredients are there.
         */
        private Recipe<S> offer(String id, RecipeType recipe, Recipe.Rank rank) {
            // A tank that is too small never has enough, so for it any of each counts.
            if (!holds(recipe.used(), !ListedRecipes.hasTanksFor(entry, recipe, percent(UpgradeType.CAPACITY)))) {
                return null;
            }
            // The slots answer nothing while they are empty, and a recipe may need nothing from them.
            Optional<List<S>> taken = recipe.ingredients().isEmpty()
                    ? Optional.of(List.of())
                    : host.pick(recipe.ingredients().stream()
                            .sorted(Comparator.comparing(
                                    ingredient -> ingredient.what().by()))
                            .toList());
            if (taken.isEmpty()) {
                return null;
            }
            List<S> results = ListedRecipes.results(recipe, host);
            String refusal = refusal(id, recipe, results, tanks().energyOf(recipe.used()));
            if (!refusal.isEmpty()) {
                blocked = refusal;
                return null;
            }
            List<Integer> chances =
                    recipe.results().stream().map(RecipeType.Result::chance).toList();
            return new Recipe<>(
                    taken.get(), results, recipe.joules(), chances, rank, recipe.used(), made(recipe), recipe.heat());
        }

        /**
         * Asks the rule what becomes of a job whose work is done.
         *
         * @return the job as it goes on, or null while it waits
         */
        private Job<S> finish(MachineRule rule, Job<S> job) {
            BlockView view = view(pos, host);
            JobView done = new JobView(
                    counted(job.ingredients()), counted(job.results()), job.used(), contents(job.made()), job.joules());
            Finish given;
            try {
                given = calls.ask(() -> rule.finish(machineView(view), done));
            } finally {
                CallSurroundings.end(view);
            }
            if (!given.reason().isEmpty()) {
                remember(pos, view);
                held = given.reason();
                return null;
            }
            Job<S> after = added(job, given);
            remember(pos, view);
            return after;
        }

        /** The same checks as for a recipe: an addon that answers too much gets nothing. */
        private Job<S> added(Job<S> job, Finish given) {
            if (given.items().isEmpty() && given.contents().isEmpty()) {
                return job.finish(job.results(), job.made());
            }
            List<S> more = ListedRecipes.results(given.items(), host);
            if (more == null) {
                throw new DomainException(type + ": its rule adds an item that does not exist");
            }
            List<S> results = new ArrayList<>(job.results());
            results.addAll(more);
            if (!host.slots().couldFit(results)) {
                throw new DomainException(type + ": its rule adds more than the output slots can ever hold");
            }
            List<MachineTanks.Output> extra = given.contents().stream()
                    .map(amount -> new MachineTanks.Output(
                            amount.kind(),
                            new TankData(amount.content(), amount.amount(), lists.energyValue(amount.content()))))
                    .toList();
            if (Machine.energy(extra) > job.spare()) {
                throw new DomainException(type + ": its rule adds more energy than went into the job");
            }
            List<MachineTanks.Output> made = new ArrayList<>(job.made());
            for (MachineTanks.Output output : extra) {
                int at = IntStream.range(0, made.size())
                        .filter(i -> made.get(i).kind().equals(output.kind())
                                && made.get(i)
                                        .data()
                                        .content()
                                        .equals(output.data().content()))
                        .findFirst()
                        .orElse(-1);
                if (at < 0) {
                    made.add(output);
                } else {
                    // The lower worth, so that the sum is never worth more than its parts.
                    TankData one = made.get(at).data();
                    made.set(
                            at,
                            new MachineTanks.Output(
                                    output.kind(),
                                    new TankData(
                                            one.content(),
                                            one.amount() + output.data().amount(),
                                            Math.min(one.worth(), output.data().worth()))));
                }
            }
            if (!extra.isEmpty() && !tanks().couldHold(made)) {
                throw new DomainException(type + ": its rule adds more than the output tanks can ever hold");
            }
            return job.finish(results, made);
        }

        private Map<String, Integer> counted(List<S> stacks) {
            Map<String, Integer> counts = new LinkedHashMap<>();
            stacks.forEach(stack -> counts.merge(items.id(stack), items.count(stack), Integer::sum));
            return counts;
        }

        private List<ContentAmount> contents(List<MachineTanks.Output> made) {
            return made.stream()
                    .map(output -> new ContentAmount(
                            output.kind(),
                            output.data().content(),
                            output.data().amount()))
                    .toList();
        }

        private long stored() {
            return machine.data().tanks().stream()
                            .filter(tank -> !tank.input())
                            .mapToLong(tank -> tank.data().amount())
                            .sum()
                    + host.slots().stored();
        }

        @Override
        public BlockHost.Tanks forPipes() {
            if (entry == null || misfit) {
                return new BlockHost.Tanks(100, lists.runnableRecipes().keySet());
            }
            forget();
            if (toldPipes != null) {
                return toldPipes;
            }
            MachineTanks tanks = tanks();
            Set<String> refused = lists.runnableRecipes().entrySet().stream()
                    .filter(listed -> !runs(
                            listed.getKey(),
                            listed.getValue(),
                            () -> tanks.energyOf(listed.getValue().used())))
                    .map(Map.Entry::getKey)
                    .collect(Collectors.toSet());
            toldPipes = new BlockHost.Tanks(percent(UpgradeType.CAPACITY), refused);
            return toldPipes;
        }

        private void forget() {
            if (answeredTick != ticks || answeredData != machine.data() || answeredChanges != lists.changes()) {
                answeredTick = ticks;
                answeredData = machine.data();
                answeredChanges = lists.changes();
                toldPipes = null;
                wanted.clear();
            }
        }

        @Override
        public Container beside(FaceMode mode, String cargo, Container found) {
            if (entry == null || misfit || cargo.equals(ContentKind.ITEMS)) {
                return found;
            }
            boolean input = mode == FaceMode.PUSH;
            if (entry.tanks().stream()
                    .noneMatch(slot -> slot.input() == input && slot.kind().equals(cargo))) {
                return found;
            }
            return new TankSide(
                    this,
                    cargo,
                    input,
                    this::tanks,
                    machine::keep,
                    (content, worth, tank, inputs) -> kept(cargo, content, worth, inputs).stream()
                            .anyMatch(recipe ->
                                    tank.data().content() != null || fitsBeside(recipe, content, tank, inputs)),
                    (what, cause) -> log.error(type + " at " + pos + ": " + what, cause));
        }

        private List<RecipeType> kept(String kind, String content, long worth, List<Tank> inputs) {
            forget();
            return wanted.computeIfAbsent(
                    List.of(kind, content, worth),
                    key -> wanted(kind, content, worth, inputs).toList());
        }

        /** @return the recipes with this liquid that the machine runs once it is there at {@code worth} */
        private Stream<RecipeType> wanted(String kind, String content, long worth, List<Tank> inputs) {
            return lists.runnableRecipes().entrySet().stream()
                    .filter(listed -> listed.getValue().used().stream()
                                    .anyMatch(used -> used.kind().equals(kind)
                                            && used.content().equals(content))
                            && runs(
                                    listed.getKey(),
                                    listed.getValue(),
                                    () -> energyWhenThere(
                                            listed.getValue(), new ContentAmount(kind, content, 1), worth, inputs)))
                    .map(Map.Entry::getValue);
        }

        /**
         * The one answer, for the machine and its pipes, to whether this recipe may run now.
         *
         * @param results what a job gives, or null if a result has no item
         * @param energyIn the energy of the liquids it takes, empty if they are not there or are too much to count
         * @return why not, as a text key, or empty
         */
        private String refusal(String id, RecipeType recipe, List<S> results, OptionalLong energyIn) {
            if (!ListedRecipes.hasTanksFor(entry, recipe, percent(UpgradeType.CAPACITY))) {
                return "technicalcore.machine.tankTooSmall";
            }
            // A result without an item would take the ingredients and give nothing.
            if (results == null) {
                return "technicalcore.machine.noResult";
            }
            if (energyIn.isEmpty()) {
                return "technicalcore.machine.tooMuchEnergy";
            }
            RecipeHeat heat = recipe.heat();
            if (heat.needs() > 0 && !heats()) {
                return "technicalcore.machine.needsHeat";
            }
            // Without a temperature of its own the job takes heat of any, so it may give none back hotter.
            if (heats() && heat.needs() == 0 && heat.givenCelsius() > HeatLoad.AIR) {
                return "technicalcore.machine.heatTooHot";
            }
            if (!machine.covers(energyIn.getAsLong(), price(recipe.joules()), made(recipe), heat)) {
                lists.warnOnce(
                        AddonLists.RECIPES,
                        id,
                        "energy",
                        "Recipe " + id + " does not run: it gives more energy than it takes");
                return "technicalcore.machine.tooMuchEnergy";
            }
            return "";
        }

        /** Whether the machine takes this recipe up, given the energy of its liquids. */
        private boolean runs(String id, RecipeType recipe, Supplier<OptionalLong> energyIn) {
            try {
                return recipe.bench().equals(entry.bench())
                        && refusal(id, recipe, ListedRecipes.results(recipe, host), energyIn.get())
                                .isEmpty();
            } catch (RuntimeException | java.lang.Error e) {
                lists.skip(AddonLists.RECIPES, id, e);
                return false;
            }
        }

        /**
         * The energy of its liquids once they are there, counted as the job will: no higher than the worth in the tank.
         *
         * @param offered the liquid on its way, which will be worth {@code worth} a unit
         */
        private OptionalLong energyWhenThere(RecipeType recipe, ContentAmount offered, long worth, List<Tank> inputs) {
            try {
                long energy = 0;
                for (ContentAmount used : recipe.used()) {
                    long value = lists.energyValue(used.content());
                    if (used.kind().equals(offered.kind()) && used.content().equals(offered.content())) {
                        value = Math.min(value, worth);
                    } else {
                        value = inputs.stream()
                                .filter(tank -> tank.cargo().equals(used.kind())
                                        && used.content().equals(tank.data().content()))
                                .mapToLong(tank -> tank.data().worth())
                                .findFirst()
                                .stream()
                                .map(held -> Math.min(held, lists.energyValue(used.content())))
                                .findFirst()
                                .orElse(value);
                    }
                    energy = Math.addExact(energy, Math.multiplyExact(used.amount(), value));
                }
                return OptionalLong.of(energy);
            } catch (ArithmeticException e) {
                return OptionalLong.empty();
            }
        }

        /** Whether the recipe still has a tank for everything it needs once {@code content} is in {@code empty}. */
        private boolean fitsBeside(RecipeType recipe, String content, Tank empty, List<Tank> inputs) {
            List<ContentAmount> left = new ArrayList<>(recipe.used());
            List<Tank> free = new ArrayList<>();
            for (Tank tank : inputs) {
                String held = tank == empty ? content : tank.data().content();
                if (held == null) {
                    free.add(tank);
                    continue;
                }
                ContentAmount need = left.stream()
                        .filter(used -> used.kind().equals(tank.cargo())
                                && used.content().equals(held))
                        .findFirst()
                        .orElse(null);
                long size =
                        tank == empty ? tank.room() : tank.room() + tank.data().amount();
                // A content this recipe does not use, or one in a tank too small for it.
                if (need == null || need.amount() > size) {
                    return false;
                }
                left.remove(need);
            }
            free.sort(Comparator.comparingLong(Tank::room));
            for (ContentAmount need : left.stream()
                    .sorted(Comparator.comparingLong(ContentAmount::amount))
                    .toList()) {
                Tank tank = free.stream()
                        .filter(each -> each.cargo().equals(need.kind()) && each.room() >= need.amount())
                        .findFirst()
                        .orElse(null);
                if (tank == null) {
                    return false;
                }
                free.remove(tank);
            }
            return true;
        }

        private List<MachineTanks.Output> made(RecipeType recipe) {
            return recipe.made().stream()
                    .map(poured -> new MachineTanks.Output(
                            poured.kind(),
                            new TankData(poured.content(), poured.amount(), lists.energyValue(poured.content()))))
                    .toList();
        }

        private MachineTanks tanks() {
            List<Tank> in = new ArrayList<>();
            List<Tank> out = new ArrayList<>();
            for (MachineType.TankSlot slot : entry.tanks()) {
                List<Tank> side = slot.input() ? in : out;
                int index = side.size();
                TankData held = machine.data().tanks().stream()
                        .filter(tank -> tank.input() == slot.input() && tank.index() == index)
                        .map(MachineTanks.Stored::data)
                        .findFirst()
                        .orElse(TankData.EMPTY);
                side.add(new Tank(slot.kind(), ListedRecipes.capacity(slot, percent(UpgradeType.CAPACITY)), held));
            }
            return new MachineTanks(in, out, lists::energyValue);
        }

        /** A full tank empties by itself or by pipes. A missing one needs the addon or the admin. */
        private String waits(MachineTanks tanks, Recipe<S> next) {
            List<MachineTanks.Output> made = new ArrayList<>();
            boolean full = false;
            for (Job<S> job : machine.data().jobs()) {
                made.addAll(job.made());
                if (job.done() && !tanks.fits(job.made())) {
                    if (!tanks.couldHold(job.made()) && !tanks.hasTankForEach(job.made())) {
                        if (reported.add("noTank " + pos)) {
                            log.warn(type + " at " + pos
                                    + ": a finished job waits, no output tank of this machine can hold what it made");
                        }
                        return "technicalcore.machine.noTank";
                    }
                    full = true;
                }
            }
            if (!full
                    && state == MachineState.OUTPUT_FULL
                    && next != null
                    && !next.made().isEmpty()) {
                if (!tanks.couldHold(next.made())) {
                    return "technicalcore.machine.noTank";
                }
                made.addAll(next.made());
                full = !tanks.fits(made);
            }
            return full ? "technicalcore.machine.tankFull" : "";
        }

        /** A broken machine drops its items. What is in its tanks, or went into a job from them, is gone. */
        private boolean losesContents(MachineData<S> data) {
            return entry != null && !entry.tanks().isEmpty()
                    || !data.tanks().isEmpty()
                    || data.jobs().stream()
                            .anyMatch(
                                    job -> !job.used().isEmpty() || !job.made().isEmpty());
        }

        private long waiting() {
            return machine.data().jobs().stream().filter(Job::done).count();
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            MachineData<S> data = machine.data();
            return new Readout(
                            BlockKind.MACHINE,
                            type,
                            access,
                            closed,
                            entry == null ? Readout.State.TYPE_MISSING : shown(),
                            data.energy(),
                            entry == null ? 0 : capacity(),
                            entry == null
                                    ? 0
                                    : watts() * Math.max(1, data.jobs().size() - waiting()),
                            data.jobs().stream().mapToLong(Job::paid).sum(),
                            data.jobs().stream().mapToLong(Job::joules).sum(),
                            data.tier(),
                            entry == null
                                    ? Map.of()
                                    : entry.next(data.tier())
                                            .map(MachineType.Tier::price)
                                            .orElse(Map.of()),
                            data.upgrades().stream().map(items::id).toList(),
                            entry == null ? 0 : entry.upgradeSlots(),
                            null,
                            null,
                            Map.of(),
                            null,
                            "",
                            null,
                            null,
                            null,
                            false,
                            chances(data),
                            losesContents(data),
                            lines(data),
                            data.jobs().stream()
                                    .mapToLong(job -> job.heat().gives())
                                    .sum(),
                            sides(closed),
                            data.jobs().stream().map(this::jobLine).toList(),
                            null,
                            List.of())
                    .withReason(reason(data))
                    .withMissing(missing)
                    .withWrong(wrong);
        }

        private Readout.JobLine jobLine(Job<S> job) {
            Map<String, Integer> results = new LinkedHashMap<>();
            job.results().forEach(stack -> results.merge(items.id(stack), items.count(stack), Integer::sum));
            return new Readout.JobLine(
                    results,
                    job.made().stream()
                            .map(out -> new ContentAmount(
                                    out.kind(), out.data().content(), out.data().amount()))
                            .toList(),
                    job.paid(),
                    job.joules());
        }

        /** What can cross a side of it, and what each face lets through now. */
        private List<Readout.Channel> sides(Set<Face> closed) {
            if (entry == null) {
                return List.of();
            }
            Map<String, Boolean> channels = new LinkedHashMap<>();
            channels.put(ContentKind.ITEMS, false);
            entry.tanks().forEach(tank -> channels.put(tank.kind(), false));
            channels.put(entry.power(), !heats());
            // Any machine can give the heat of a recipe off; only one that runs on heat also takes it.
            channels.putIfAbsent(PowerKind.HEAT, true);
            return channels.entrySet().stream()
                    .map(channel -> {
                        Map<Face, SideMode> set = machine.data().sides().getOrDefault(channel.getKey(), Map.of());
                        Map<Face, SideMode> faces = new EnumMap<>(Face.class);
                        for (Face face : Face.values()) {
                            faces.put(
                                    face, set.getOrDefault(face, closed.contains(face) ? SideMode.OFF : SideMode.BOTH));
                        }
                        return new Readout.Channel(channel.getKey(), channel.getValue(), faces);
                    })
                    .toList();
        }

        private List<TankLine> lines(MachineData<S> data) {
            if (entry == null || misfit) {
                return data.tanks().stream()
                        .map(tank -> line(tank.input(), tank.kind(), tank.data(), 0))
                        .toList();
            }
            MachineTanks tanks = tanks();
            return Stream.concat(
                            tanks.inputs().stream().map(tank -> line(true, tank.cargo(), tank.data(), tank.capacity())),
                            tanks.outputs().stream()
                                    .map(tank -> line(false, tank.cargo(), tank.data(), tank.capacity())))
                    .toList();
        }

        private String reason(MachineData<S> data) {
            if (misfit) {
                return "technicalcore.machine.shapeChanged";
            }
            if (paused()) {
                return waits;
            }
            if (data.jobs().isEmpty() && !blocked.isEmpty()) {
                return blocked;
            }
            // Asked here: the pipes take the heat after the step of the machine.
            return waits.isEmpty() && (heatLost || machine.heatOwed() > 0) ? "technicalcore.machine.heatLost" : waits;
        }

        private Map<String, Integer> chances(MachineData<S> data) {
            Map<String, Integer> odds = new LinkedHashMap<>();
            for (Job<S> job : data.jobs()) {
                for (int i = 0; i < job.chances().size(); i++) {
                    if (job.chances().get(i) < 1_000) {
                        odds.put(items.id(job.results().get(i)), job.chances().get(i));
                    }
                }
            }
            return odds;
        }

        private Readout.State shown() {
            return switch (state) {
                case IDLE, BROKEN -> Readout.State.IDLE;
                case WORKING, FINISHED -> Readout.State.WORKING;
                case NO_POWER -> Readout.State.NO_POWER;
                case OUTPUT_FULL -> Readout.State.OUTPUT_FULL;
                case TYPE_MISSING -> Readout.State.TYPE_MISSING;
            };
        }

        private long watts() {
            return Math.max(1, entry.tier(machine.data().tier()).watts() * percent(UpgradeType.SPEED) / 100);
        }

        private long capacity() {
            return Math.max(1, entry.tier(machine.data().tier()).capacity() * percent(UpgradeType.CAPACITY) / 100);
        }

        /**
         * The best recipe. While its results have no room, another may start instead, but only one that takes nothing
         * of what it would take, so a full output never turns an input into something else. Once something is taken out,
         * the room is kept for the best one, so a smaller recipe cannot use it up bit by bit. One that would not fit
         * even into empty outputs gets no room kept.
         */
        private Recipe<S> recipe() {
            // One that never fits is not waited for, so it holds nothing back.
            Predicate<Recipe<S>> fitting = each -> host.slots().couldFit(each.results());
            Recipe<S> best = choose(fitting);
            if (best == null) {
                Recipe<S> never = choose(any -> true);
                if (never != null) {
                    crowded = "technicalcore.machine.tooBig";
                    blocked = "";
                }
                return never;
            }
            if (room(best)) {
                return best;
            }
            Recipe<S> other = choose(fitting.and(apart(best)).and(this::room));
            blocked = "";
            if (other != null && hold > 0) {
                crowded = "technicalcore.machine.roomKept";
                return best;
            }
            return other == null ? best : other;
        }

        /** @return what the recipe that is closest to starting still lacks, or null */
        private Readout.Missing lacked() {
            BlockHost.Partial best = host.partial(entry).orElse(null);
            for (var listed : lists.runnableRecipes().entrySet()) {
                RecipeType type = listed.getValue();
                if (!type.bench().equals(entry.bench())
                        || !ListedRecipes.hasTanksFor(entry, type, ListedRecipes.LARGEST_PERCENT)) {
                    continue;
                }
                try {
                    BlockHost.Partial found = partial(listed.getKey(), type);
                    if (found != null && (best == null || found.closerThan(best))) {
                        best = found;
                    }
                } catch (RuntimeException | java.lang.Error e) {
                    lists.skip(AddonLists.RECIPES, listed.getKey(), e);
                }
            }
            return best == null ? null : best.missing();
        }

        private BlockHost.Partial partial(String id, RecipeType type) {
            int met = 0;
            boolean some = false;
            Readout.Missing first = null;
            for (var ingredient : type.ingredients()) {
                if (host.pick(List.of(ingredient)).isPresent()) {
                    met++;
                    some = true;
                } else {
                    some |= host.pick(List.of(new RecipeType.Ingredient(ingredient.what(), 1)))
                            .isPresent();
                    first = first == null ? Readout.Missing.of(ingredient.what()) : first;
                }
            }
            for (ContentAmount used : type.used()) {
                if (holds(List.of(used), false)) {
                    met++;
                    some = true;
                } else {
                    some |= holds(List.of(used), true);
                    first = first == null ? Readout.Missing.of(used) : first;
                }
            }
            int exact = (int) type.ingredients().stream()
                    .filter(ingredient -> ingredient.what().by() == ItemMatch.By.ITEM)
                    .count();
            var rank = new Recipe.Rank(
                    type.ingredients().size() + type.used().size(),
                    exact + type.used().size(),
                    id);
            return some && first != null ? new BlockHost.Partial(met, rank, first) : null;
        }

        /** Recipes that take nothing of what this one takes. */
        private Predicate<Recipe<S>> apart(Recipe<S> from) {
            Set<String> taken = from.ingredients().stream().map(items::id).collect(Collectors.toSet());
            Set<List<String>> used = from.used().stream()
                    .map(each -> List.of(each.kind(), each.content()))
                    .collect(Collectors.toSet());
            return each -> each.ingredients().stream().noneMatch(stack -> taken.contains(items.id(stack)))
                    && each.used().stream().noneMatch(one -> used.contains(List.of(one.kind(), one.content())));
        }

        private boolean room(Recipe<S> recipe) {
            return machine.room(recipe, host.slots(), tanks());
        }

        /** The one of the bench, or one of our list that comes before it. */
        private Recipe<S> choose(Predicate<Recipe<S>> wanted) {
            Recipe<S> best = host.nextRecipe(entry, wanted);
            blocked = "";
            for (var listed : lists.runnableRecipes().entrySet()) {
                RecipeType type = listed.getValue();
                int exact = (int) type.ingredients().stream()
                        .filter(ingredient -> ingredient.what().by() == ItemMatch.By.ITEM)
                        .count();
                // A liquid is named exactly.
                var rank = new Recipe.Rank(
                        type.ingredients().size() + type.used().size(),
                        exact + type.used().size(),
                        listed.getKey());
                if (!type.bench().equals(entry.bench())
                        || !ListedRecipes.hasTanksFor(entry, type, ListedRecipes.LARGEST_PERCENT)) {
                    continue;
                }
                if (best != null && best.rank().compareTo(rank) <= 0) {
                    continue;
                }
                try {
                    Recipe<S> found = offer(listed.getKey(), type, rank);
                    if (found != null && wanted.test(found)) {
                        best = found;
                    }
                } catch (RuntimeException | java.lang.Error e) {
                    lists.skip(AddonLists.RECIPES, listed.getKey(), e);
                }
            }
            if (best != null) {
                blocked = "";
            }
            return best;
        }

        /** @return whether the input tanks hold what is used, or with {@code any} some of each */
        private boolean holds(List<ContentAmount> used, boolean any) {
            return used.stream()
                    .collect(Collectors.groupingBy(
                            wanted -> List.of(wanted.kind(), wanted.content()),
                            Collectors.summingLong(ContentAmount::amount)))
                    .entrySet()
                    .stream()
                    .allMatch(wanted -> machine.data().tanks().stream()
                                    .filter(tank -> tank.input()
                                            && wanted.getKey()
                                                    .equals(List.of(
                                                            tank.kind(),
                                                            tank.data().content())))
                                    .mapToLong(tank -> tank.data().amount())
                                    .sum()
                            >= (any ? 1 : wanted.getValue()));
        }

        /** The job keeps this price, so taking the upgrade out later changes nothing for it. */
        private Recipe<S> priced(Recipe<S> recipe) {
            return recipe == null
                    ? null
                    : recipe.at(
                            price(recipe.joules()),
                            recipe.chances().stream()
                                    .map(chance -> chance >= 1_000
                                            ? chance
                                            : (int) Math.min(1_000, chance * percent(UpgradeType.CHANCE) / 100))
                                    .toList());
        }

        private long price(long joules) {
            return Math.clamp(joules * percent(UpgradeType.ENERGY) / 100, 1, Cable.MAX);
        }

        /** What {@link #percent} worked out, for these upgrades and this count of list changes. */
        private final Map<String, Long> percents = new HashMap<>();

        private List<S> percentsOf;
        private long percentsAt;

        private long percent(String value) {
            List<S> upgrades = machine.data().upgrades();
            long changes = lists.changes();
            // The same list object is the same upgrades: MachineData's lists never change.
            if (upgrades != percentsOf || changes != percentsAt) {
                percents.clear();
                percentsOf = upgrades;
                percentsAt = changes;
            }
            // Asked every step and at every pipe offer, and reading the list copies all of it.
            return percents.computeIfAbsent(value, each -> (long) Math.clamp(100L + change(each), 10, 1_000));
        }

        /** @return what the upgrades in this machine add up to for a value */
        private int change(String value) {
            int sum = 0;
            for (S upgrade : machine.data().upgrades()) {
                String item = items.id(upgrade);
                sum += lists.upgrades().all().values().stream()
                        .filter(known -> known.item().equals(item))
                        .mapToInt(known -> known.changes().getOrDefault(value, 0))
                        .findFirst()
                        .orElse(0);
            }
            return sum;
        }

        /** Counts the deliveries, each of which ends one job. */
        private final class Counting implements Slots<S> {

            private final Slots<S> slots;
            private int delivered;

            private Counting(Slots<S> slots) {
                this.slots = slots;
            }

            @Override
            public boolean take(List<S> ingredients) {
                return slots.take(ingredients);
            }

            @Override
            public boolean fits(List<S> results) {
                return slots.fits(results);
            }

            @Override
            public boolean add(List<S> results) {
                boolean added = slots.add(results);
                if (added) {
                    delivered++;
                }
                return added;
            }
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return machineFormat.write(new MachineBlock<>(type, access, closed, machine.data()));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            Machine.Broken<S> broken = machine.breakUp();
            return new Removed<>(broken.drops(), Optional.empty(), broken.energyLost());
        }

        @Override
        public boolean empty() {
            return machine.data().equals(new MachineData<S>(1, List.of(), List.of(), 0, List.of()));
        }
    }

    private final String world;
    private final String gridId;
    /** How many blocks a link to a switch reaches along each axis: the {@code signal-reach} setting. */
    IntSupplier signalReach = this::settingReach;

    /** Gives 0 to 999 for a chance result. Tests replace it. */
    IntSupplier dice = () -> ThreadLocalRandom.current().nextInt(1_000);

    private final AddonLists lists;
    private final ItemStacks<S> items;
    private final EventPublisher events;
    private final Log log;
    /** The approved limit for reading engines again. */
    private static final int SOURCE_MILLIS = 5_000;

    private static final int CONVERTER_MILLIS = 1_000;

    /** A sleeping machine looks again after this, for what changes without a sign, such as a material's items. */
    private static final int SLEEP_MILLIS = 60_000;

    /** Measures how long addon code takes. */
    private final LongSupplier nanos;
    /** The frequency API, injected when tests plug a fake in; resolved from ControlCore on first use otherwise. */
    private FrequenciesApi frequencies;

    /** Which signal blocks send on which frequency, indexed by frequency so a receiver need not walk every sender. */
    private final Map<String, Set<BlockPos>> sendersByFrequency = new HashMap<>();

    /** Paused lines that were logged, by where, until they have worked again. */
    private final Map<BlockPos, Fault> faults = new HashMap<>();

    private final SaveFormat<MachineBlock<MachineData<S>>> machineFormat;
    private final PowerGrid grid = PowerGrid.electricity();
    private final PowerGrid heat = PowerGrid.heat();
    /** The lines of each kind of power an addon added, made when a block first needs them. */
    private final Map<String, PowerGrid> kinds = new LinkedHashMap<>();

    private final ShaftGrid shafts = new ShaftGrid();
    private final PipeGrid pipes = new PipeGrid();
    private final Map<BlockPos, Block<S>> blocks = new LinkedHashMap<>();
    /** The blocks that do something by themselves. Cables and batteries only take part in their line. */
    private final Map<BlockPos, Block<S>> working = new LinkedHashMap<>();

    private final Map<BlockPos, Block<S>> sensors = new LinkedHashMap<>();
    /** The breakers and placers among them. */
    private final Map<BlockPos, Block<S>> diggers = new LinkedHashMap<>();
    /** Loaded senders and receivers, in position order so that shares never depend on load order. */
    private final Map<BlockPos, Block<S>> wireless = new TreeMap<>();

    /** Which of them is served first, so that all get a turn at the limit. */
    private int turn;

    /** What the current step has to announce. */
    private final List<BlockEvent> happened = new ArrayList<>();

    /** The errors already in the log, so a broken addon does not fill it with one line for each block. */
    private final Set<String> reported = new HashSet<>();

    private Step last;
    private int sinceSave;
    /** Milliseconds these blocks have run. */
    private long clock;

    private record Rest(long until, int waited) {}

    /** Tanks of other mods that threw while taking, left alone for a while. */
    private final Map<BlockPos, Rest> resting = new HashMap<>();

    /** The state of the addon lists these blocks follow. */
    private long knownChanges;

    /**
     * @param world name of the world these blocks are in
     * @param gridId what they move with, or empty for the world itself
     */
    public PlacedBlocks(
            String world, String gridId, AddonLists lists, ItemStacks<S> items, EventPublisher events, Log log) {
        this(world, gridId, lists, items, events, log, null, System::nanoTime);
    }

    public PlacedBlocks(
            String world,
            String gridId,
            AddonLists lists,
            ItemStacks<S> items,
            EventPublisher events,
            Log log,
            LongSupplier nanos) {
        this(world, gridId, lists, items, events, log, null, nanos);
    }

    /** Like the public constructor, but the frequency API is injected so tests can plug a fake in. */
    public PlacedBlocks(
            String world,
            String gridId,
            AddonLists lists,
            ItemStacks<S> items,
            EventPublisher events,
            Log log,
            FrequenciesApi frequencies) {
        this(world, gridId, lists, items, events, log, frequencies, System::nanoTime);
    }

    PlacedBlocks(
            String world,
            String gridId,
            AddonLists lists,
            ItemStacks<S> items,
            EventPublisher events,
            Log log,
            FrequenciesApi frequencies,
            LongSupplier nanos) {
        this.world = world;
        this.gridId = gridId;
        this.lists = lists;
        this.items = items;
        this.events = events;
        this.log = log;
        this.nanos = nanos;
        this.frequencies = frequencies;
        machineFormat = MachineFormats.machine(items::write, items::read);
    }

    private FrequenciesApi frequencies() {
        if (frequencies == null) {
            frequencies = ControlCoreApi.get().frequencies();
        }
        return frequencies;
    }

    public PowerGrid grid() {
        return grid;
    }

    /** @return how the shafts turn. Only for reading. */
    public ShaftGrid shafts() {
        return shafts;
    }

    /**
     * Adds a block that was placed or loaded.
     *
     * @param type id of its entry in the addon lists
     * @param saved what it saved, or null for a new block
     * @param facing where its top points after it was turned; only turning blocks use it
     */
    public void load(BlockPos pos, BlockKind kind, String type, SavedData saved, Face facing, BlockHost<S> host) {
        if (blocks.containsKey(pos)) {
            throw new DomainException("There is already a block at " + pos);
        }
        // Read first: if it changes while the block is made, the next step only loads the block once more.
        Object entry = entryOf(kind, type);
        String power = powerOf(entry);
        // The item of an empty block holds only its list: the block starts new and takes the list over.
        Access listed = onlyItemData(kind, saved) ? MachineFormats.access(saved.values(), false) : null;
        if (listed != null) {
            saved = null;
        }
        Object held = saved == null ? null : heldPower(saved);
        // A kind that is not there keeps the block off anyway, for that reason.
        boolean otherKind = power != null && holdsPower(saved) && there(power) && !held.equals(power);
        Block<S> block = otherKind
                ? otherKind(pos, kind, type, saved, host)
                : switch (kind) {
                    case LINE -> cable(pos, type, saved, host);
                    case STORE -> battery(pos, type, saved, host);
                    case SOURCE -> source(pos, type, saved, facing, host);
                    case MACHINE -> machine(pos, type, saved, host, facing);
                    case SHAFT -> part(kind, type, Part.shaft(Part.Axis.of(facing)), host);
                    case FUSE -> fuse(pos, type, saved, facing, host);
                    case SMALL_GEAR -> part(kind, type, Part.gear(Part.Axis.of(facing), false), host);
                    case LARGE_GEAR -> part(kind, type, Part.gear(Part.Axis.of(facing), true), host);
                    case GEARBOX -> part(kind, type, Part.gearbox(), host);
                    case CONVERTER -> converter(pos, type, saved, facing, host);
                    case PIPE -> pipe(pos, type, saved, host);
                    case TANK -> tank(pos, type, saved, host);
                    case BIG_TANK -> bigTank(pos, type, saved, host);
                    case BIG_TANK_CASING -> tankCasing(pos, type, saved, host);
                    case USER -> user(pos, type, saved, host);
                    case DIGGER -> digger(pos, type, saved, host);
                    case SIGNAL -> signalBlock(pos, type, saved, host);
                    case COLLECTOR -> collector(pos, type, saved, host);
                    case SORTER -> sorter(pos, type, saved, host);
                    case SENDER, RECEIVER -> wireless(kind, pos, type, saved, host);
                };
        if (listed != null) {
            block.access = listed;
        }
        block.facing = facing;
        block.entry = entry;
        block.kindEntry = kindOf(entry);
        block.memory = saved == null ? null : saved.values().get("Memory");
        if (block.body instanceof MachineBody machine
                && saved != null
                && saved.values().get(COMPLETED) instanceof Number time) {
            machine.since = time.longValue();
            holdings.seen(machine.since);
        }
        // Electricity is not named: a save that names nothing holds it.
        block.power = otherKind || power == null || power.equals(PowerKind.ELECTRICITY) ? null : power;
        if (block.grid == null) {
            block.grid = grid;
        }
        blocks.put(pos, block);
        tankLayoutChanged(kind);
        attach(pos, block);
        if (block.body instanceof WirelessBody) {
            wireless.put(pos, block);
        }
        if (kind == BlockKind.SIGNAL) {
            registerSender(pos, block);
        }
        if (kind == BlockKind.SOURCE
                || kind == BlockKind.MACHINE
                || kind == BlockKind.CONVERTER
                || kind == BlockKind.USER
                || kind == BlockKind.DIGGER
                || kind == BlockKind.COLLECTOR
                || kind == BlockKind.BIG_TANK
                || kind == BlockKind.SORTER) {
            working.put(pos, block);
        }
        if (kind == BlockKind.DIGGER) {
            diggers.put(pos, block);
        }
        if (block.body instanceof StockBody) {
            sensors.put(pos, block);
        }
    }

    private static final String POWER = "Power";
    private static final long STOCK_MILLIS = 500;

    private static final String COMPLETED = "Completed";

    /** How old the look at a structure may get. */
    private static final int COUNT_MILLIS = 1_000;
    /** The safety net for a change that no count shows. */
    private static final int CHECK_MILLIS = 10_000;

    private final Holdings holdings = new Holdings(0);

    /** The power a block of this entry holds, as its save names it; null for a block that holds none. */
    private static String powerOf(Object entry) {
        return switch (entry) {
            case LineType line -> line.kind();
            case StoreType store -> store.kind();
            case SourceType source -> source.kind();
            case UserType user -> user.kind();
            case DiggerType digger -> digger.kind();
            case MachineType machine -> machine.power();
            case ConverterType converter ->
                converter.to() == null ? converter.kind() : converter.kind() + ">" + converter.to();
            case null, default -> null;
        };
    }

    private boolean there(String power) {
        return Arrays.stream(power.split(">")).allMatch(kind -> carried(kind) || PowerKind.ROTATION.equals(kind));
    }

    private static Object heldPower(SavedData saved) {
        Object named = saved.values().get(POWER);
        if (named != null) {
            return named;
        }
        // Only a heated cable says how much heat a degree takes.
        return saved.values().containsKey("PerDegree") ? PowerKind.HEAT : PowerKind.ELECTRICITY;
    }

    private static boolean holdsPower(SavedData saved) {
        return saved != null
                && (saved.values().containsKey("Jobs")
                        || saved.values().containsKey("Job")
                        || Stream.of(
                                        "Energy",
                                        "BurnMillis",
                                        "FuelAmount",
                                        "Millijoules",
                                        "Thousandths",
                                        "Heat",
                                        "Opened")
                                .anyMatch(key ->
                                        saved.values().get(key) instanceof Number number && number.longValue() > 0));
    }

    /** Stays off and touches nothing, so that no kind of power ever turns into another. */
    private Block<S> otherKind(BlockPos pos, BlockKind kind, String type, SavedData saved, BlockHost<S> host) {
        log.warn(type + " at " + pos + " stays off and keeps its data: it holds another kind of power");
        Body<S> body = new Off<>(kind, type, saved, Readout.State.OTHER_KIND, null);
        if (kind == BlockKind.LINE) {
            Set<Face> closed = understand(pos, kind, type, CableData.FORMAT, saved)
                    .map(CableData::closed)
                    .orElse(Set.of());
            return new Block<>(kind, type, host, body, Access.NOBODY, closed, saved);
        }
        Access access = MachineFormats.access(
                saved.values(), Boolean.TRUE.equals(saved.values().get("Private")));
        return new Block<>(kind, type, host, body, access, Set.of(), saved);
    }

    private Object entryOf(BlockKind kind, String type) {
        if (kind == BlockKind.BIG_TANK) {
            return lists.tanks().find(OwnBlocks.TANK).orElse(null);
        }
        AddonList<?> list = switch (kind) {
            case LINE -> lists.lines();
            case STORE, SENDER, RECEIVER -> lists.stores();
            case USER -> lists.users();
            case DIGGER -> lists.diggers();
            case SIGNAL -> lists.signals();
            case SOURCE -> lists.sources();
            case MACHINE -> lists.machines();
            case CONVERTER -> lists.converters();
            case PIPE -> lists.pipes();
            case TANK -> lists.tanks();
            case BIG_TANK, BIG_TANK_CASING, SHAFT, SMALL_GEAR, LARGE_GEAR, GEARBOX, COLLECTOR, SORTER, FUSE -> null;
        };
        return list == null ? null : list.find(type).orElse(null);
    }

    /** @return the added kinds of power a list entry names, with null for each that is not one */
    private Object kindOf(Object entry) {
        List<String> named = switch (entry) {
            case LineType line -> List.of(line.kind());
            case StoreType store -> List.of(store.kind());
            case SourceType source -> List.of(source.kind());
            case UserType user -> List.of(user.kind());
            case DiggerType digger -> List.of(digger.kind());
            case MachineType machine -> List.of(machine.power());
            case ConverterType converter -> Arrays.asList(converter.kind(), converter.to());
            case null, default -> List.of();
        };
        return named.stream()
                .map(kind -> kind == null ? null : lists.powerKinds().find(kind).orElse(null))
                .toList();
    }
    /** Loads the blocks again whose entry was added, replaced or taken out. A stopped one gets a new try that way. */
    private void followLists() {
        long now = lists.changes();
        if (now == knownChanges) {
            return;
        }
        knownChanges = now;
        reported.clear();
        for (Map.Entry<BlockPos, Block<S>> entry : List.copyOf(blocks.entrySet())) {
            Block<S> block = entry.getValue();
            // By identity: the same entry added again is a new try.
            Object current = entryOf(block.kind, block.type);
            if (current != block.entry || !Objects.equals(kindOf(current), block.kindEntry)) {
                try {
                    loadAgain(entry.getKey(), block);
                } catch (RuntimeException | LinkageError e) {
                    log.error("Could not load " + block.type + " at " + entry.getKey() + " again", e);
                }
            }
        }
    }

    private void loadAgain(BlockPos pos, Block<S> block) {
        SavedData data;
        try {
            data = stamped(block);
        } catch (RuntimeException | LinkageError e) {
            log.error("Could not save " + block.type + " at " + pos + ", so it goes on with its old numbers", e);
            return;
        }
        store(pos, block, data);
        try {
            unload(pos);
            load(pos, block.kind, block.type, data, block.facing, block.host);
        } catch (RuntimeException | LinkageError e) {
            keepOff(pos, block, data);
            log.error("Could not load " + block.type + " at " + pos + " again, so it is off", e);
        }
        Block<S> loaded = blocks.get(pos);
        loaded.identity = block.identity;
        // Still the old data if it could not be saved, so that it is tried again.
        loaded.lastSaved = block.lastSaved;
    }

    private void keepOff(BlockPos pos, Block<S> block, SavedData data) {
        Block<S> half = blocks.remove(pos);
        if (half != null) {
            try {
                takeOut(pos, half);
            } catch (RuntimeException | LinkageError e) {
                log.error("Could not take " + block.type + " at " + pos + " out of its lines", e);
            }
        }
        Body<S> body = new Off<>(block.kind, block.type, data, Readout.State.UNREADABLE, null);
        Block<S> off = new Block<>(block.kind, block.type, block.host, body, block.access, block.closed, data);
        off.facing = block.facing;
        // Its old entry, so the next change of the lists tries again.
        off.entry = block.entry;
        off.kindEntry = block.kindEntry;
        off.grid = block.grid;
        // Kept for its identity and data even if the log fails right after.
        off.identity = block.identity;
        off.lastSaved = block.lastSaved;
        blocks.put(pos, off);
    }

    private void attach(BlockPos pos, Block<S> block) {
        if (block.body.device() != null) {
            block.grid.attach(
                    pos,
                    block.body.device(),
                    cableFaces(block, powerChannel(block), SideMode::in),
                    cableFaces(block, powerChannel(block), SideMode::out));
        }
        if (block.body.second() != null) {
            block.second.attach(
                    pos,
                    block.body.second(),
                    cableFaces(block, PowerKind.HEAT, SideMode::in),
                    cableFaces(block, PowerKind.HEAT, SideMode::out));
        }
        if (block.body.part() != null) {
            shafts.add(pos, block.body.part());
            block.body.drive(shafts, pos);
            shafts.lines().setFaces(pos, shaftOpenFaces(block));
        }
        if (block.body instanceof PipeBody<S> pipe) {
            pipes.add(pos, pipe.entry, block.access, pipe.save.faces());
        }
    }

    private void detach(BlockPos pos, Block<S> block) {
        if (block.body.device() != null) {
            block.grid.detach(pos);
        }
        if (block.body.second() != null) {
            block.second.detach(pos);
        }
        if (block.body.part() != null) {
            shafts.remove(pos);
        }
        if (block.body instanceof PipeBody<S>) {
            pipes.remove(pos);
        }
    }

    /** What a pipe may use beside it. A private block of ours serves only pipes of its owner. */
    Container beside(BlockPos pos, Face face, String cargo) {
        Block<S> pipe = blocks.get(pos);
        BlockHost.Neighbour found = pipe.host.beside(face, this::forPipes);
        if (found == null
                || !allows(
                        pipe, found, ((PipeBody<S>) pipe.body).save.face(face).mode())) {
            return null;
        }
        if (!found.ours()) {
            Rest rest = resting.get(found.pos());
            if (rest != null && clock < rest.until()) {
                return null;
            }
            return found.container() instanceof Sink sink
                    ? new Honest(found.pos(), found.container(), sink)
                    : found.container();
        }
        Block<S> there = blocks.get(found.pos());
        if (there == null || there.body instanceof Off<S>) {
            return null;
        }
        FaceMode mode = ((PipeBody<S>) pipe.body).save.face(face).mode();
        SideMode side = side(there, cargo, face.opposite());
        if (mode == FaceMode.PULL ? !side.out() : mode == FaceMode.PUSH ? !side.in() : side == SideMode.OFF) {
            return null;
        }
        PlayerId owner = pipe.access.owner();
        if (!there.access.allows(owner)) {
            return null;
        }
        return there.body.beside(mode, cargo, found.container());
    }

    /** Another mod's tank, counted only between nothing and what it was offered, so it cannot make or lose any. */
    private final class Honest implements Container, Sink {
        private final Container of;
        private final Sink sink;

        private final BlockPos at;

        private Honest(BlockPos at, Container of, Sink sink) {
            this.at = at;
            this.of = of;
            this.sink = sink;
        }

        @Override
        public long receive(String content, long most, long worth) {
            long taken;
            try {
                taken = sink.receive(content, most, worth);
                resting.remove(at);
            } catch (RuntimeException | LinkageError | StackOverflowError | AssertionError e) {
                // It may hold it already, so giving it back could double it. It is left alone for longer each time.
                rest(at);
                log.warn("A tank of another mod, " + of.getClass().getName() + ", threw while taking " + most + " of "
                        + content + ", which counts as gone: " + e);
                return most;
            }
            if ((taken < 0 || taken > most)
                    && reported.add("dishonest " + of.getClass().getName())) {
                log.warn("A tank of another mod, " + of.getClass().getName() + ", said it took " + taken + " of the "
                        + most + " it was offered");
            }
            return Math.clamp(taken, 0, most);
        }

        @Override
        public long wouldTake(String content, long most, long worth) {
            return Math.clamp(sink.wouldTake(content, most, worth), 0, most);
        }

        @Override
        public Object identity() {
            return of.identity();
        }

        @Override
        public String cargo() {
            return of.cargo();
        }

        @Override
        public int slots() {
            return of.slots();
        }

        @Override
        public String offered(int slot) {
            return of.offered(slot);
        }

        @Override
        public boolean offeredMatches(int slot, String entry) {
            return of.offeredMatches(slot, entry);
        }

        @Override
        public long count(String entry, boolean into, long upTo) {
            return Math.clamp(of.count(entry, into, upTo), -1, upTo);
        }

        @Override
        public long move(int slot, long most, Container into) {
            return of.move(slot, most, into);
        }
    }

    /** Leaves another mod's container alone, for longer each time it throws again. */
    private void rest(BlockPos at) {
        Rest before = resting.get(at);
        // One try may see it throw more than once.
        if (before != null && clock < before.until()) {
            return;
        }
        int wait = before == null ? 1_000 : Math.min(2 * before.waited(), 8_000);
        resting.put(at, new Rest(clock + wait, wait));
    }

    /**
     * Whether another mod's code is anywhere between the throw and our pipe tick, which none of it calls. So a method
     * its container inherits, a helper of its own, or our code called wrongly by it all count, and so does the game's.
     */
    private static boolean theirFault(Throwable error) {
        for (StackTraceElement frame : error.getStackTrace()) {
            String at = frame.getClassName();
            if (at.startsWith(PipeGrid.class.getName())) {
                return false;
            }
            if (!at.startsWith("net.ofatech.technicalcore.") && !at.startsWith("java.") && !at.startsWith("jdk.")) {
                return true;
            }
        }
        // The JVM may leave the trace out, and then nobody can tell.
        return error.getStackTrace().length == 0;
    }

    /** Whether what is there is another mod's, which then only drops out. Said once for each kind of error. */
    private boolean foreignFailed(BlockPos pipe, Face face, Throwable error) {
        Block<S> block = blocks.get(pipe);
        BlockHost.Neighbour found = block == null ? null : block.host.beside(face, this::forPipes);
        if (found == null || found.ours() || !theirFault(error)) {
            return false;
        }
        rest(found.pos());
        String kind = found.container().getClass().getName();
        if (reported.add("threw " + kind + error.getClass().getName())) {
            log.error("A container of another mod, " + kind + ", beside the pipe at " + pipe + " threw", error);
        }
        return true;
    }

    private BlockHost.Tanks forPipes(BlockPos pos) {
        Block<S> block = blocks.get(pos);
        return block == null ? new BlockHost.Tanks(100, Set.of()) : block.body.forPipes();
    }

    private boolean allows(Block<S> pipe, BlockHost.Neighbour found, FaceMode mode) {
        return allows(pipe.access.owner(), found.pos(), found.ours(), mode == FaceMode.PULL);
    }

    private boolean allows(PlayerId owner, BlockPos target, boolean ours, boolean pulls) {
        return lists.pipeRules().allows(new PipeUse(owner, address(target)), ours, pulls);
    }

    /** @return false if the admin or a protection mod keeps this pipe away from the block that is there now */
    boolean mayTouch(BlockPos pos, Face face, FaceMode mode) {
        Block<S> pipe = blocks.get(pos);
        BlockHost.Neighbour found = pipe.host.beside(face, this::forPipes);
        return found == null || allows(pipe, found, mode);
    }

    /** @return whether there is a working pipe here */
    boolean setPipeFace(BlockPos pos, Face face, PipeFace setting) {
        Block<S> block = blocks.get(pos);
        if (block == null || !(block.body instanceof PipeBody<S> pipe)) {
            return false;
        }
        detach(pos, block);
        pipe.save = pipe.save.with(face, setting);
        attach(pos, block);
        save(pos, block);
        return true;
    }

    /** Why the set of this pulling face waits, or {@link PipeGrid.Waiting#NONE}. */
    PipeGrid.Waiting pipeWaitingAt(BlockPos pos, Face face) {
        return pipes.waitingAt(pos, face);
    }

    /** A private pipe joins other pipes than an open one. */
    private void setAccess(BlockPos pos, Block<S> block, Access access) {
        boolean pipe = block.body instanceof PipeBody<S>;
        if (pipe) {
            detach(pos, block);
        }
        if (!Objects.equals(block.access.owner(), access.owner())) {
            tankLayoutChanged(block.kind);
        }
        block.access = access;
        if (pipe) {
            attach(pos, block);
        }
        save(pos, block);
    }

    /** A face set by name keeps that; any other is off if it is closed and lets everything through if not. */
    private SideMode side(Block<S> block, String channel, Face face) {
        if (block.body instanceof MachineBody machine) {
            SideMode set = machine.machine
                    .data()
                    .sides()
                    .getOrDefault(channel, Map.of())
                    .get(face);
            if (set != null) {
                return set;
            }
        }
        return block.closed.contains(face) ? SideMode.OFF : SideMode.BOTH;
    }

    private Set<Face> cableFaces(Block<S> block, String channel, Predicate<SideMode> way) {
        Set<Face> faces = EnumSet.noneOf(Face.class);
        for (Face face : Face.values()) {
            if (way.test(side(block, channel, face))) {
                faces.add(face);
            }
        }
        if (block.body instanceof ConverterBody<?> converter) {
            faces.remove(converter.facing);
        }
        return faces;
    }

    /** The channel of its own lines; only a machine can set one apart from another. */
    private String powerChannel(Block<S> block) {
        return block.body instanceof MachineBody machine && machine.entry != null
                ? machine.entry.power()
                : PowerKind.HEAT;
    }

    /**
     * Chooses which way a converter works. What is in its buffer stays.
     *
     * @return whether there is a working converter here
     */
    boolean setMode(BlockPos pos, Readout.Mode mode) {
        Block<S> block = blocks.get(pos);
        if (block == null || !(block.body instanceof ConverterBody<S> converter)) {
            return false;
        }
        if (converter.toShaft == (mode == Readout.Mode.TO_SHAFT)) {
            return true;
        }
        detach(pos, block);
        converter.toShaft = !converter.toShaft;
        attach(pos, block);
        save(pos, block);
        return true;
    }

    /** @return whether there is a working block here that is turned by hand */
    boolean press(BlockPos pos) {
        Block<S> block = blocks.get(pos);
        if (block == null || !(block.body instanceof ShareEngineBody<S> body) || !(body.share instanceof Crank crank)) {
            return false;
        }
        crank.press();
        return true;
    }

    /** @return whether there was an open fuse here to close */
    boolean resetFuse(BlockPos pos) {
        Block<S> block = blocks.get(pos);
        if (block == null || !(block.body instanceof FuseBody<S> fuse) || fuse.save.kept() == null) {
            return false;
        }
        detach(pos, block);
        fuse.save = FuseSave.CLOSED;
        attach(pos, block);
        save(pos, block);
        return true;
    }

    /** Makes a player the owner of a block that was just placed. */
    public void own(BlockPos pos, PlayerId player) {
        Block<S> block = blocks.get(pos);
        if (block != null && block.access != Access.UNREADABLE) {
            Access owned = new Access(player, false);
            if (player != null && player.equals(block.access.owner())) {
                owned = owned.withTrusted(block.access.trusted());
            }
            setAccess(pos, block, owned);
            if (block.kind.tuned()) {
                rebindSignalFrequency(pos, block, player);
            }
        }
    }

    /** @return who may use, change and break the block. A block that is not ours is open to everyone. */
    public Access access(BlockPos pos) {
        Block<S> block = blocks.get(pos);
        return block == null ? Access.NOBODY : block.access;
    }

    Optional<SavedData> bigTankDiscardCandidate(BlockPos pos, Predicate<String> known) {
        Block<S> block = blocks.get(pos);
        if (block == null || block.kind != BlockKind.BIG_TANK) {
            return Optional.empty();
        }
        if (block.body instanceof BigTankBody tank) {
            String liquid = tank.tank.data().content();
            return liquid != null && !known.test(liquid)
                    ? Optional.of(tank.data(block.access, block.closed))
                    : Optional.empty();
        }
        return block.body instanceof Off<S> off
                        && off.why() == Readout.State.UNREADABLE
                        && lists.tanks().find(OwnBlocks.TANK).isPresent()
                ? Optional.ofNullable(off.untouched())
                : Optional.empty();
    }

    Result<Void> discardBigTank(BlockPos pos, Predicate<String> history) {
        Block<S> block = blocks.get(pos);
        BigTankBody tank = block.body instanceof BigTankBody big ? big : null;
        String loss;
        if (tank == null) {
            try {
                block.host.keepUnreadableBigTankSave();
            } catch (IOException e) {
                log.error("Could not keep a copy of the big tank save at " + pos + "; nothing was discarded", e);
                return Result.failure(Error.unavailable(
                        "Machine.BigTankDiscardBackup", "Could not keep a copy of the save; nothing was discarded"));
            }
            loss = "unreadable save v" + block.lastSaved.version();
        } else {
            TankData contents = tank.tank.data();
            loss = contents.content() + ": " + contents.amount() + " mL, " + contents.worth() + " J/L";
        }
        var cleared = new BigTankSave(TankData.EMPTY, tank == null ? 0 : tank.since);
        SavedData next = BigTankSave.FORMAT.write(new MachineBlock<>(block.type, block.access, block.closed, cleared));
        if (!history.test(loss)) {
            return Result.failure(Error.unavailable(
                    "Machine.BigTankDiscardHistory", "History refused the entry; nothing was discarded"));
        }
        block.host.save(next);
        block.lastSaved = next;
        if (tank == null) {
            long capacity = lists.tanks().find(OwnBlocks.TANK).orElseThrow().amount();
            block.body = new BigTankBody(pos, block.type, cleared, capacity);
            block.memory = null;
        } else {
            tank.tank.restore(TankData.EMPTY);
        }
        return Result.success();
    }

    public boolean bigTankMayChange(BlockPos at, Function<BlockPos, Site.Cell> cell) {
        Block<S> target = blocks.get(at);
        Site.Cell standing = cell.apply(at);
        if (standing == null) {
            return target == null || (target.kind != BlockKind.BIG_TANK && target.kind != BlockKind.BIG_TANK_CASING);
        }
        if (BIG_TANK_ASSET.equals(standing.block())) {
            return BigTankBreak.allows(List.of(at), main -> readBigTank(main, at, target, standing));
        }
        if (!CASING_ASSET.equals(standing.block())) {
            return true;
        }
        Set<BlockPos> candidates = new LinkedHashSet<>();
        for (Face facing : List.of(Face.NORTH, Face.EAST, Face.SOUTH, Face.WEST)) {
            for (var part : BIG_TANK_SHAPE.parts()) {
                Offset offset = part.at();
                candidates.add(Pattern.place(at, facing, new Offset(-offset.right(), -offset.up(), -offset.back())));
            }
        }
        return BigTankBreak.allows(List.copyOf(candidates), main -> readBigTank(main, at, target, cell.apply(main)));
    }

    private Result<Optional<Tank>> readBigTank(BlockPos main, BlockPos target, Block<S> casing, Site.Cell standing) {
        if (standing == null) {
            return Result.failure(Error.conflict("Machine.BigTankUnknown", "Wait for the big tank's area and data"));
        }
        if (!BIG_TANK_ASSET.equals(standing.block()) || !main.equals(standing.origin())) {
            return Result.success(Optional.empty());
        }
        Block<S> block = blocks.get(main);
        if (block == null || !(block.body instanceof BigTankBody tank)) {
            return Result.failure(Error.conflict("Machine.BigTankUnknown", "Wait for the big tank's area and data"));
        }
        if (!main.equals(target)) {
            Face facing = bigTankFacing(block);
            if (facing.y() != 0
                    || BIG_TANK_SHAPE.parts().stream()
                            .noneMatch(part ->
                                    Pattern.place(main, facing, part.at()).equals(target))) {
                return Result.success(Optional.empty());
            }
            if (casing != null
                    && casing.body instanceof TankCasing<?>
                    && (casing.access.owner() == null || !casing.access.owner().equals(block.access.owner()))) {
                return Result.success(Optional.empty());
            }
        }
        return Result.success(Optional.of(tank.tank));
    }

    /** @return something that is the same as long as it is the same block, or null if there is none */
    Object identity(BlockPos pos) {
        Block<S> block = blocks.get(pos);
        return block == null ? null : block.identity;
    }

    public Optional<Readout> readout(BlockPos pos) {
        Block<S> block = blocks.get(pos);
        if (block == null) {
            return Optional.empty();
        }
        Readout readout = own(block).withFacesChange(facesChange(block));
        int top = block.body.topCelsius();
        if (top > 0) {
            readout = readout.withHeat(celsiusBeside(pos), top);
        }
        if (block.body.neededCelsius() > 0) {
            readout = boiling(pos, block, readout);
        }
        Line line = block.body.part() == null ? null : shafts.lines().lineAt(pos);
        // A line has no speed between a change and the next step.
        LineSpeed speed = line == null ? null : shafts.lines().speed(line);
        if (speed == null || readout.state() == Readout.State.FUSE_OPEN) {
            return Optional.of(readout);
        }
        Turning turning = new Turning(shafts.lines().speedOf(pos), speed.force(), speed.load(), speed.at());
        return Optional.of(readout.withTurning(turningState(pos, readout.state(), stateOf(line, speed)), turning));
    }

    private Readout boiling(BlockPos pos, Block<S> block, Readout readout) {
        Integer celsius = celsiusBeside(pos);
        readout = readout.withHeat(celsius, block.body.neededCelsius());
        if (readout.state() != Readout.State.READY) {
            return readout;
        }
        if (celsius == null) {
            return readout.withState(Readout.State.NOT_NOW).withReason("technicalcore.boiler.noHeat");
        }
        return celsius <= block.body.neededCelsius()
                ? readout.withState(Readout.State.NOT_NOW).withReason("technicalcore.boiler.tooCold")
                : readout.withState(Readout.State.WORKING);
    }

    /** @return the temperature of the hottest heat line connected here, or null if there is none */
    private Integer celsiusBeside(BlockPos pos) {
        return heat.linesAt(pos).stream()
                .map(heat.lines()::status)
                .map(line -> (int) HeatLoad.celsius(line.stored(), line.capacity()))
                .max(Integer::compare)
                .orElse(null);
    }

    /** @return what the block says about itself, without its line */
    private static Readout own(Block<?> block) {
        Readout readout = block.body.readout(block.access, block.closed);
        return block.stoppedBy != null ? readout.withState(Readout.State.FAILED) : readout;
    }

    /** @return the most useful of what the block says and what its line says */
    private Readout.State turningState(BlockPos pos, Readout.State own, Readout.State line) {
        if (own.isProblem()) {
            return own;
        }
        if (line.isProblem()) {
            return line;
        }
        ShaftLines lines = shafts.lines();
        if (lines.isAgainst(pos)) {
            return Readout.State.TURNS_AGAINST;
        }
        if (lines.isTooSlow(pos)) {
            return Readout.State.TOO_SLOW;
        }
        return own == Readout.State.READY ? line : own;
    }

    private Readout.State stateOf(Line line, LineSpeed speed) {
        if (shafts.lines().pausedBy(line) != null) {
            return Readout.State.FAILED;
        }
        return switch (speed.state()) {
            case TURNING -> Readout.State.TURNING;
            case NO_FORCE -> Readout.State.NO_FORCE;
            case OVERLOADED -> Readout.State.OVERLOADED;
            case TIED -> Readout.State.TIED;
            case TOO_FAST -> Readout.State.TOO_FAST;
            case GEARS_CONTRADICT -> Readout.State.GEARS_CONTRADICT;
            case GEARS_TOO_FAR -> Readout.State.GEARS_TOO_FAR;
        };
    }

    /** @return whether an error had stopped the block here, or a line it is on */
    public boolean resume(BlockPos pos) {
        Block<S> block = blocks.get(pos);
        if (block != null && block.stoppedBy != null) {
            block.stoppedBy = null;
            return true;
        }
        boolean resumed = false;
        for (PowerGrid power : powerGrids()) {
            Line cables = power.lines().lineAt(pos);
            if (cables != null && power.lines().status(cables).pausedBy() != null) {
                power.lines().resume(cables);
                resumed = true;
            }
        }
        Line turning = shafts.lines().lineAt(pos);
        if (turning != null && shafts.lines().pausedBy(turning) != null) {
            shafts.lines().resume(turning);
            resumed = true;
        }
        Line piped = pipes.lineAt(pos);
        if (piped != null && pipes.pausedBy(piped) != null) {
            pipes.resume(piped);
            resumed = true;
        }
        return resumed;
    }

    /** @return everything an admin should look at, each line once */
    public List<Problem> problems() {
        List<Problem> problems = new ArrayList<>();
        blocks.forEach((pos, block) -> {
            if (block.body instanceof CableBody<S>) {
                return;
            }
            Readout.State state = own(block).state();
            if (state.isProblem()) {
                problems.add(new Problem(pos, block.type, state, reason(block.stoppedBy)));
            }
        });
        for (PowerGrid power : powerGrids()) {
            for (Line line : power.lines().all()) {
                LineStatus status = power.lines().status(line);
                Readout.State state = stateOf(status);
                if (state.isProblem()) {
                    BlockPos pos = state == Readout.State.AT_LIMIT ? status.weakest() : Collections.min(line.members());
                    problems.add(new Problem(pos, blocks.get(pos).type, state, reason(status.pausedBy())));
                }
            }
        }
        for (Line line : shafts.lines().all()) {
            LineSpeed speed = shafts.lines().speed(line);
            if (speed == null || !stateOf(line, speed).isProblem()) {
                continue;
            }
            Readout.State state = stateOf(line, speed);
            boolean named = state != Readout.State.FAILED && !speed.at().isEmpty();
            BlockPos pos = named ? speed.at().getFirst() : Collections.min(line.members());
            String detail = named ? places(speed.at()) : reason(shafts.lines().pausedBy(line));
            problems.add(new Problem(pos, blocks.get(pos).type, state, detail));
        }
        for (Line line : pipes.all()) {
            Throwable error = pipes.pausedBy(line);
            if (error != null) {
                BlockPos pos = Collections.min(line.members());
                problems.add(new Problem(pos, blocks.get(pos).type, Readout.State.FAILED, reason(error)));
            }
        }
        return problems;
    }

    private static Readout.State stateOf(LineStatus status) {
        if (status.pausedBy() != null) {
            return Readout.State.FAILED;
        }
        return status.atLimit() ? Readout.State.AT_LIMIT : Readout.State.READY;
    }

    private static String places(List<BlockPos> at) {
        return at.stream().map(pos -> pos.x() + "," + pos.y() + "," + pos.z()).collect(Collectors.joining(" / "));
    }

    private static String reason(Throwable error) {
        if (error == null) {
            return "";
        }
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }

    boolean setPrivate(BlockPos pos, boolean closed) {
        Block<S> block = blocks.get(pos);
        if (block == null || block.body instanceof Off<S>) {
            return false;
        }
        setAccess(pos, block, block.access.withClosed(closed));
        return true;
    }

    /** @return whether there is a working block here */
    boolean trust(BlockPos pos, PlayerId player, boolean trusted) {
        Block<S> block = blocks.get(pos);
        if (block == null || block.body instanceof Off<S>) {
            return false;
        }
        Set<PlayerId> now = new HashSet<>(block.access.trusted());
        if (trusted) {
            now.add(player);
        } else {
            now.remove(player);
        }
        setAccess(pos, block, block.access.withTrusted(now));
        return true;
    }

    Result<Void> addUpgrade(BlockPos pos, String item, MachineActions.Purse<S> purse) {
        return withMachine(pos, body -> {
            if (lists.upgrades().all().values().stream()
                    .noneMatch(known -> known.item().equals(item)
                            // A rule may read a value of its own.
                            && (known.changesOurMachines()
                                    || body.entry.rule().isPresent()
                                            && !known.changes().isEmpty()))) {
                return Result.failure(Error.validation("Machine.NotAnUpgrade", "This item is not an upgrade"));
            }
            if (body.machine.data().upgrades().size() >= body.entry.upgradeSlots()) {
                return Result.failure(Error.conflict("Machine.NoUpgradeSlot", "There is no free upgrade slot"));
            }
            Optional<List<S>> taken = purse.take(Map.of(item, 1));
            if (taken.isEmpty()) {
                return notEnough();
            }
            taken.get().forEach(upgrade -> body.machine.addUpgrade(upgrade, body.entry.upgradeSlots()));
            return Result.success();
        });
    }

    Result<Void> removeUpgrade(BlockPos pos, int index, MachineActions.Purse<S> purse) {
        return withMachine(pos, body -> {
            Optional<S> removed = body.machine.removeUpgrade(index);
            if (removed.isEmpty()) {
                return Result.failure(Error.notFound("Machine.NoUpgrade", "This upgrade is no longer there"));
            }
            purse.give(removed.get());
            return Result.success();
        });
    }

    Result<Void> raiseTier(BlockPos pos, int from, MachineActions.Purse<S> purse) {
        return withMachine(pos, body -> {
            int tier = body.machine.data().tier();
            if (tier != from) {
                return Result.failure(Error.conflict("Machine.TierChanged", "This machine already has another tier"));
            }
            Optional<MachineType.Tier> next = body.entry.next(tier);
            if (next.isEmpty()) {
                return Result.failure(Error.conflict("Machine.HighestTier", "This machine has the highest tier"));
            }
            Optional<List<S>> paid = purse.take(next.get().price());
            if (paid.isEmpty()) {
                return notEnough();
            }
            body.machine.raiseTier(next.get().capacity(), paid.get());
            return Result.success();
        });
    }

    private Result<Void> withMachine(BlockPos pos, Function<MachineBody, Result<Void>> action) {
        Block<S> block = blocks.get(pos);
        if (block == null || !(block.body instanceof PlacedBlocks<S>.MachineBody body) || body.entry == null) {
            return MachineActions.off();
        }
        Result<Void> result = action.apply(body);
        if (result.isSuccess()) {
            save(pos, block);
        }
        return result;
    }

    Result<Void> emptyBucket(BlockPos pos, List<Bucket> buckets, MachineActions.Purse<S> purse) {
        Block<S> block = blocks.get(pos);
        BigTankBody big = block != null && block.body instanceof BigTankBody body ? body : null;
        Check shape = big == null ? null : big.shape();
        if (shape != null) {
            if (shape.state() == Check.State.CANNOT_TELL) {
                return Result.failure(
                        Error.conflict("Machine.BigTankUnknown", "Wait for the big tank's area and data"));
            }
            if (shape.state() == Check.State.NOT_COMPLETE) {
                return Result.failure(
                        Error.conflict("Machine.BigTankIncomplete", "Complete the big tank before filling it"));
            }
        }
        return withTank(pos, tank -> {
            if (tank.room() < Bucket.MILLILITRES) {
                return Result.failure(Error.conflict("Machine.TankFull", "There is no room for a bucket"));
            }
            boolean carriesEnergy = false;
            for (Bucket bucket : buckets) {
                // A bucket keeps no value, so it would invent one or lose one.
                if (tank.accepts(bucket.liquid()) && lists.energyValue(bucket.liquid()) > 0) {
                    carriesEnergy = true;
                    continue;
                }
                if (tank.cargo().equals(ContentKind.LIQUIDS)
                        && tank.accepts(bucket.liquid())
                        && purse.take(Map.of(bucket.full(), 1)).isPresent()) {
                    tank.fill(bucket.liquid(), Bucket.MILLILITRES);
                    if (big != null) {
                        big.settle(shape);
                    }
                    purse.giveNew(bucket.empty());
                    return Result.success();
                }
            }
            return carriesEnergy
                    ? energyBucket()
                    : Result.failure(
                            Error.conflict("Machine.NoFullBucket", "You carry no full bucket that fits this tank"));
        });
    }

    Result<Void> fillBucket(BlockPos pos, List<Bucket> buckets, MachineActions.Purse<S> purse) {
        return withTank(pos, tank -> {
            if (tank.data().amount() < Bucket.MILLILITRES) {
                return Result.failure(Error.conflict("Machine.TankLow", "There is not enough for a bucket"));
            }
            if (tank.data().worth() > 0 || lists.energyValue(tank.data().content()) > 0) {
                return energyBucket();
            }
            for (Bucket bucket : buckets) {
                if (tank.cargo().equals(ContentKind.LIQUIDS)
                        && bucket.liquid().equals(tank.data().content())
                        && purse.take(Map.of(bucket.empty(), 1)).isPresent()) {
                    tank.drain(Bucket.MILLILITRES);
                    purse.giveNew(bucket.full());
                    return Result.success();
                }
            }
            return Result.failure(Error.conflict("Machine.NoEmptyBucket", "You carry no empty bucket for this liquid"));
        });
    }

    private static Result<Void> energyBucket() {
        return Result.failure(Error.conflict("Machine.EnergyBucket", "A bucket cannot hold a liquid with energy"));
    }

    private Result<Void> withTank(BlockPos pos, Function<Tank, Result<Void>> action) {
        Block<S> block = blocks.get(pos);
        if (block == null || block.body instanceof Off<S>) {
            return MachineActions.off();
        }
        Tank tank = block.body.bucketTank();
        if (tank == null) {
            return Result.failure(Error.conflict("Machine.NoTank", "This block is not a tank"));
        }
        Result<Void> result = action.apply(tank);
        if (result.isSuccess()) {
            save(pos, block);
        }
        return result;
    }

    private static Result<Void> notEnough() {
        return Result.failure(Error.conflict("Machine.NotEnoughItems", "You do not have the items this needs"));
    }

    /** @return the faces of the block that connect to no cable */
    public Set<Face> closed(BlockPos pos) {
        Block<S> block = blocks.get(pos);
        return block == null ? Set.of() : block.closed;
    }

    private static boolean facesChange(Block<?> block) {
        return !(block.body instanceof Off<?>)
                && (block.kind == BlockKind.LINE
                        || block.kind == BlockKind.TANK
                        || block.kind == BlockKind.BIG_TANK
                        || block.body.device() != null);
    }

    /** @return whether there is a block here whose faces can change */
    public boolean setFace(BlockPos pos, Face face, boolean open) {
        Block<S> block = blocks.get(pos);
        if (block == null || !facesChange(block)) {
            return false;
        }
        Set<Face> closed = EnumSet.noneOf(Face.class);
        closed.addAll(block.closed);
        if (open) {
            closed.remove(face);
        } else {
            closed.add(face);
        }
        block.closed = Set.copyOf(closed);
        // The whole face was opened or closed, so what was set on it by name no longer holds.
        if (block.body instanceof MachineBody machine) {
            List.copyOf(machine.machine.data().sides().keySet())
                    .forEach(channel -> machine.machine.setSide(channel, face, null));
        }
        facesChanged(pos, block);
        return true;
    }

    /** @return whether there is a working machine here with that channel */
    public boolean setSide(BlockPos pos, Face face, String channel, SideMode mode) {
        Block<S> block = blocks.get(pos);
        if (block == null
                || !(block.body instanceof MachineBody machine)
                || machine.sides(block.closed).stream()
                        .noneMatch(found -> found.id().equals(channel))) {
            return false;
        }
        machine.machine.setSide(channel, face, mode);
        facesChanged(pos, block);
        return true;
    }

    /** @return whether there is a working machine here */
    boolean setRun(BlockPos pos, Run run) {
        Block<S> block = blocks.get(pos);
        if (block == null || !(block.body instanceof MachineBody machine)) {
            return false;
        }
        machine.machine.wire(machine.machine.data().wiring().with(run));
        save(pos, block);
        return true;
    }

    /**
     * Makes the machine listen to a switch.
     *
     * @param by the player who chose it, who must be allowed to use it just as the machine's owner must
     * @return whether it listens now
     */
    boolean link(BlockPos pos, BlockPos source, PlayerId by) {
        Block<S> block = blocks.get(pos);
        if (block == null || !(block.body instanceof MachineBody machine) || !linkable(pos, source, by)) {
            return false;
        }
        machine.wire(pos, block, new BlockPos(source.x() - pos.x(), source.y() - pos.y(), source.z() - pos.z()));
        return true;
    }

    /**
     * Makes the machine listen to a ControlCore frequency instead of a placed switch.
     *
     * @param by the player who chose it; the machine's owner must be able to listen to the frequency
     * @return whether it listens now
     */
    boolean linkFrequency(BlockPos pos, String frequency, PlayerId by) {
        Block<S> block = blocks.get(pos);
        if (block == null || !(block.body instanceof MachineBody machine) || frequency == null) {
            return false;
        }
        PlayerId owner = block.access.owner();
        if (owner == null) {
            return false;
        }
        Frequency tuned = frequencies().find(frequency).orElse(null);
        if (!allowsFrequency(tuned, owner) || (by != null && !allowsFrequency(tuned, by))) {
            return false;
        }
        machine.wire(pos, block, frequency);
        return true;
    }

    /**
     * The {@code own} variant: a mod acting for itself links the machine to a frequency. No right to change the machine
     * is asked, but the machine's owner must be able to listen to the frequency.
     */
    boolean ownLinkFrequency(BlockPos pos, String frequency) {
        return linkFrequency(pos, frequency, null);
    }

    private boolean linkable(BlockPos pos, BlockPos source, PlayerId by) {
        Block<S> block = blocks.get(pos);
        Ground ground = block == null ? null : block.host.ground();
        PlayerId owner = block == null ? null : block.access.owner();
        return ground != null
                && owner != null
                && by != null
                && ground.claimsReadable()
                && inReach(pos, source)
                && signalAt(source, ground) != Signal.UNKNOWN
                && mayListen(source, owner)
                && mayListen(source, by)
                && ground.use(owner, source) == Site.Land.ALLOWED
                && ground.use(by, source) == Site.Land.ALLOWED;
    }

    /** @return the switches that {@link #link} would take from this player now, nearest first */
    List<SwitchChoice> switches(BlockPos pos, PlayerId by) {
        return blocks.entrySet().stream()
                .filter(entry -> entry.getValue().kind == BlockKind.SIGNAL && linkable(pos, entry.getKey(), by))
                .map(entry -> new SwitchChoice(entry.getKey(), entry.getValue().type))
                .sorted(Comparator.comparingInt((SwitchChoice choice) -> squared(pos, choice.at()))
                        .thenComparingInt(choice -> choice.at().y())
                        .thenComparingInt(choice -> choice.at().x())
                        .thenComparingInt(choice -> choice.at().z()))
                .toList();
    }

    /** @return the frequencies this player may use as a wireless switch, so the machine's screen can offer them */
    List<SwitchChoice> frequencyChoices(PlayerId owner, PlayerId viewer) {
        return frequencies().all().stream()
                .filter(frequency -> allowsFrequency(frequency, owner))
                .filter(frequency -> viewer == null || allowsFrequency(frequency, viewer))
                .map(frequency -> new SwitchChoice(null, frequency.name(), frequency.id()))
                .toList();
    }

    private static boolean allowsFrequency(Frequency frequency, PlayerId player) {
        return frequency != null
                && (frequency.isPublic()
                        || (player != null && frequency.owner().value().equals(player.value())));
    }

    /** Notes a signal block that sends on a ControlCore frequency, so machines listening to that frequency hear it. */
    private void registerSender(BlockPos pos, Block<S> block) {
        String frequency = sending(block);
        if (!frequency.isEmpty()) {
            sendersByFrequency
                    .computeIfAbsent(frequency, k -> new LinkedHashSet<>())
                    .add(pos);
        }
    }

    /** @return the ControlCore frequency this signal block sends on, kept in its own save field so it survives a restart */
    private String sending(Block<S> block) {
        Body<S> body = block.body;
        if (body instanceof Tuned tuned) {
            return tuned.frequency();
        }
        if (body instanceof StockBody stock) {
            return stock.data.frequency();
        }
        return "";
    }

    String sendingFrequency(BlockPos pos) {
        Block<S> block = blocks.get(pos);
        return block == null ? "" : sending(block);
    }

    /** Sets what frequency this signal block sends on, or clears it for null or empty. */
    boolean setSignalFrequency(BlockPos pos, String frequency, PlayerId viewer) {
        Block<S> block = blocks.get(pos);
        if (block == null || !block.kind.tuned() || block.body instanceof Off<S>) {
            return false;
        }
        frequency = Objects.requireNonNullElse(frequency, "");
        if (!frequency.isEmpty()) {
            Frequency tuned = frequencies().find(frequency).orElse(null);
            if (!allowsFrequency(tuned, block.access.owner()) || (viewer != null && !allowsFrequency(tuned, viewer))) {
                return false;
            }
        }
        unregisterSender(pos, block);
        Body<S> body = block.body;
        if (body instanceof Tuned heard) {
            heard.tune(frequency);
        } else if (body instanceof StockBody stock) {
            stock.data = stock.data.withFrequency(frequency);
        } else {
            return false;
        }
        if (block.kind == BlockKind.SIGNAL) {
            registerSender(pos, block);
        }
        save(pos, block);
        return true;
    }

    private void unregisterSender(BlockPos pos, Block<S> block) {
        String frequency = sending(block);
        Set<BlockPos> senders = sendersByFrequency.get(frequency);
        if (senders != null && senders.remove(pos) && senders.isEmpty()) {
            sendersByFrequency.remove(frequency);
        }
    }

    private static int squared(BlockPos from, BlockPos to) {
        int x = to.x() - from.x();
        int y = to.y() - from.y();
        int z = to.z() - from.z();
        return x * x + y * y + z * z;
    }

    /** @return what a machine is set to, or empty if there is none here */
    Optional<Wiring> wiring(BlockPos pos) {
        Block<S> block = blocks.get(pos);
        return block != null && block.body instanceof MachineBody machine
                ? Optional.of(machine.machine.data().wiring())
                : Optional.empty();
    }

    /** @return whether there is a machine here, which now listens to no switch */
    boolean unlink(BlockPos pos) {
        Block<S> block = blocks.get(pos);
        if (block == null || !(block.body instanceof MachineBody machine)) {
            return false;
        }
        machine.wire(pos, block, (BlockPos) null);
        return true;
    }

    private int settingReach() {
        return lists.signalReach();
    }

    /** @return whether the player may flip or open what is here: a private signal block is its owner's alone */
    public boolean mayUse(BlockPos pos, PlayerId player) {
        Block<S> block = blocks.get(pos);
        return block == null || block.kind != BlockKind.SIGNAL || mayListen(pos, player);
    }

    /** @return what the signal block here says. Call it on the world's thread. */
    public Signal signal(BlockPos pos) {
        Block<S> block = blocks.get(pos);
        Ground ground = block == null ? null : block.host.ground();
        return ground == null ? Signal.UNKNOWN : signalAt(pos, ground);
    }

    private Signal signalAt(BlockPos pos, Ground ground) {
        Block<S> block = blocks.get(pos);
        if (block == null) {
            return Signal.UNKNOWN;
        }
        if (block.body instanceof StockBody stock) {
            return block.stoppedBy == null ? stock.reading().signal() : Signal.UNKNOWN;
        }
        return block.body instanceof SignalBody source ? source.say(ground) : Signal.UNKNOWN;
    }

    boolean isStockSensor(BlockPos pos) {
        return sensors.containsKey(pos);
    }

    Optional<StockReading> stockSensor(BlockPos pos) {
        Block<S> block = sensors.get(pos);
        return block == null || block.stoppedBy != null
                ? Optional.empty()
                : Optional.of(((StockBody) block.body).reading());
    }

    boolean setStockThresholds(BlockPos pos, long low, long high) {
        Block<S> block = sensors.get(pos);
        if (block == null || block.stoppedBy != null) {
            return false;
        }
        StockBody stock = (StockBody) block.body;
        stock.data = new StockSensor(low, high, stock.data.on(), stock.data.frequency());
        stock.readAt = 0;
        save(pos, block);
        return true;
    }

    boolean mayUseStock(BlockPos pos, PlayerId player, boolean admin) {
        Block<S> block = blocks.get(pos);
        Ground ground = block == null ? null : block.host.ground();
        return ground != null
                && ground.claimsReadable()
                && ground.use(player, pos) == Site.Land.ALLOWED
                && block.access.use(player, admin).isSuccess();
    }

    /** A private block is for its owner and whom they trusted: no admin, and the claim's trust does not count. */
    private boolean mayListen(BlockPos source, PlayerId player) {
        return access(source).allows(player);
    }

    private boolean inReach(BlockPos from, BlockPos to) {
        int reach = signalReach.getAsInt();
        return Math.abs(to.x() - from.x()) <= reach
                && Math.abs(to.y() - from.y()) <= reach
                && Math.abs(to.z() - from.z()) <= reach;
    }

    private void facesChanged(BlockPos pos, Block<S> block) {
        if (block.kind == BlockKind.LINE) {
            block.grid.lines().setFaces(pos, open(block.closed));
        } else if (block.body.device() != null) {
            block.grid.setFaces(
                    pos,
                    cableFaces(block, powerChannel(block), SideMode::in),
                    cableFaces(block, powerChannel(block), SideMode::out));
        }
        if (block.body.second() != null) {
            block.second.setFaces(
                    pos,
                    cableFaces(block, PowerKind.HEAT, SideMode::in),
                    cableFaces(block, PowerKind.HEAT, SideMode::out));
        }
        if (block.body.part() != null) {
            shafts.lines().setFaces(pos, shaftOpenFaces(block));
        }
        save(pos, block);
    }

    /** Which shaft faces of this block are open: every joint face that is not closed. */
    private Map<Face, Object> shaftOpenFaces(Block<S> block) {
        Part part = block.body.part();
        Map<Face, Object> openShaft = new EnumMap<>(Face.class);
        part.joints().forEach((face, kind) -> {
            if (!block.closed.contains(face)) {
                openShaft.put(face, kind);
            }
        });
        return openShaft;
    }

    /**
     * Takes a block out because its area leaves memory.
     *
     * @return what it has to save, or null if there is no block or nothing to save
     */
    public SavedData unload(BlockPos pos) {
        Block<S> block = blocks.remove(pos);
        if (block == null) {
            return null;
        }
        try {
            return dataOf(pos, block);
        } finally {
            // Also when saving fails, or a block nobody lists any more would stay on its lines.
            takeOut(pos, block);
        }
    }

    private void takeOut(BlockPos pos, Block<S> block) {
        tankLayoutChanged(block.kind);
        unregisterSender(pos, block);
        holdings.release(pos);
        wireless.remove(pos);
        working.remove(pos);
        sensors.remove(pos);
        diggers.remove(pos);
        if (block.body instanceof CableBody<S>) {
            block.grid.lines().unload(pos);
        } else {
            detach(pos, block);
        }
    }

    /** Takes out a block that was broken. Empty if it was already gone, so nothing drops twice. */
    public Optional<Removed<S>> remove(BlockPos pos) {
        Block<S> block = blocks.remove(pos);
        if (block == null) {
            return Optional.empty();
        }
        tankLayoutChanged(block.kind);
        unregisterSender(pos, block);
        wireless.remove(pos);
        working.remove(pos);
        sensors.remove(pos);
        diggers.remove(pos);
        holdings.release(pos);
        Setup setup = setupOf(pos, block);
        detach(pos, block);
        Removed<S> removed = block.body.breakUp(pos);
        return Optional.of(new Removed<>(
                removed.drops(),
                // What is off hands its data on untouched, which already holds the list.
                block.body instanceof Off<S>
                        ? removed.item()
                        : Optional.ofNullable(MachineFormats.itemWithSetup(
                                MachineFormats.itemWithTrusted(
                                        removed.item()
                                                .map(item -> item.with(POWER, block.power))
                                                .orElse(null),
                                        block.access),
                                setup)),
                removed.energyLost()));
    }

    /**
     * Hands the data of a block to the one that takes its place, for example a cable that changes shape. A block that
     * cannot hand it over stays, and leaves its contents behind when it is removed.
     *
     * <p>Placing an item that keeps data does this too: the game first places an empty block, which gets the owner, and
     * then puts the one from the item in its place.
     *
     * @param next what the new block already holds, or null
     * @return what the new block has to hold, or null
     */
    public SavedData replace(BlockPos pos, BlockKind kind, String type, SavedData next) {
        Block<S> old = blocks.get(pos);
        if (old == null || old.kind != kind || !old.type.equals(type)) {
            return next;
        }
        if (kind == BlockKind.BIG_TANK && !old.body.empty()) {
            return next;
        }
        if (onlyItemData(kind, next)) {
            Access listed = MachineFormats.access(next.values(), false);
            if (Objects.equals(listed.owner(), old.access.owner())) {
                old.access = old.access.withTrusted(listed.trusted());
            }
            setUp(pos, old, next);
            return unload(pos);
        }
        // A machine whose addon was gone when it was picked up: its link cannot be checked for the new place.
        if (kind == BlockKind.MACHINE && next != null && next.values().containsKey("Signal")) {
            Map<String, Object> values = new HashMap<>(next.values());
            values.remove("Signal");
            next = new SavedData(next.version(), values);
            tellSwitchDropped(old);
        }
        // Such an item also still names its old owner. Other kinds get the placer below.
        if (kind == BlockKind.MACHINE
                && old.access.owner() != null
                && next != null
                && next.values().containsKey("Owner")) {
            PlayerId placer = old.access.owner();
            Access listed = MachineFormats.access(next.values(), false);
            Access access = new Access(placer, false);
            if (placer.equals(listed.owner())) {
                access = access.withTrusted(listed.trusted());
            }
            next = MachineFormats.withAccess(next, access);
        }
        if (next == null || kind == BlockKind.LINE) {
            return carry(kind, unload(pos), next);
        }
        if (!old.body.empty()) {
            return next;
        }
        unload(pos);
        PlayerId owner = old.access.owner();
        return switch (kind) {
            case STORE, USER, DIGGER, SIGNAL, COLLECTOR, SORTER, SENDER, RECEIVER ->
                MachineItems.placed(MachineFormats.BATTERY, next, owner).saved();
            case SOURCE ->
                MachineItems.placed(MachineFormats.GENERATOR, next, owner).saved();
            case TANK -> MachineItems.placed(TankData.FORMAT, next, owner).saved();
            case BIG_TANK ->
                MachineItems.placed(BigTankSave.FORMAT, next, owner).saved();
            case CONVERTER ->
                MachineItems.placed(ConverterSave.FORMAT, next, owner).saved();
            case PIPE -> MachineItems.placed(PipeSave.FORMAT, next, owner).saved();
            default -> next;
        };
    }

    private static boolean onlyItemData(BlockKind kind, SavedData saved) {
        return MachineFormats.onlyItemData(saved)
                && (kind != BlockKind.BIG_TANK
                        || (saved.version() == 1
                                && Set.of("Owner", "Trusted", "Setup")
                                        .containsAll(saved.values().keySet())));
    }

    private void tankLayoutChanged(BlockKind kind) {
        if (kind == BlockKind.BIG_TANK || kind == BlockKind.BIG_TANK_CASING) {
            bigTankLayoutChanges++;
        }
    }

    private Setup setupOf(BlockPos pos, Block<S> block) {
        if (!(block.body instanceof MachineBody machine)) {
            // Cables and pipes keep nothing, so they always stack.
            boolean keeps =
                    block.kind == BlockKind.STORE || block.kind == BlockKind.SOURCE || block.kind == BlockKind.TANK;
            return keeps ? new Setup(block.closed, Map.of(), Run.ALWAYS, null) : null;
        }
        Map<String, Map<Face, SideMode>> sides =
                new HashMap<>(machine.machine.data().sides());
        sides.values().removeIf(Map::isEmpty);
        Wiring wiring = machine.machine.data().wiring();
        BlockPos from = wiring.source();
        return new Setup(
                block.closed,
                sides,
                wiring.run(),
                from == null
                        ? null
                        : new BlockAddress(
                                world,
                                gridId,
                                new BlockPos(pos.x() + from.x(), pos.y() + from.y(), pos.z() + from.z())),
                wiring.frequency());
    }

    /** Gives a newly placed block what its item kept. A machine's switch is linked as by hand, by the one who placed it. */
    private void setUp(BlockPos pos, Block<S> block, SavedData item) {
        Setup setup = MachineFormats.setup(item);
        if (setup == null) {
            return;
        }
        setup.closed().forEach(face -> setFace(pos, face, false));
        if (!(block.body instanceof MachineBody)) {
            return;
        }
        setup.sides().forEach((channel, faces) -> faces.forEach((face, mode) -> setSide(pos, face, channel, mode)));
        setRun(pos, setup.run());
        String frequency = setup.switchFrequency();
        if (frequency != null && !linkFrequency(pos, frequency, block.access.owner())) {
            tellSwitchDropped(block);
        } else {
            BlockAddress at = setup.switchAt();
            if (at != null
                    && !(at.world().equals(world)
                            && at.grid().equals(gridId)
                            && link(pos, at.pos(), block.access.owner()))) {
                tellSwitchDropped(block);
            }
        }
    }

    private void tellSwitchDropped(Block<S> block) {
        if (block.access.owner() != null) {
            block.host.tell(block.access.owner(), "technicalcore.place.switch_dropped");
        }
    }

    /**
     * A placed signal block keeps its send frequency only if the new owner may still use it: public, or owned by the
     * block's new owner. Admin rights never widen this. A private name is never shown, not even to an admin. If the
     * frequency list cannot be read right now, the saved id is kept, never erased.
     */
    private void rebindSignalFrequency(BlockPos pos, Block<S> block, PlayerId newOwner) {
        String frequency = sending(block);
        if (frequency.isEmpty()) {
            return;
        }
        Frequency tuned = frequencies().find(frequency).orElse(null);
        if (tuned != null && !allowsFrequency(tuned, newOwner)) {
            // Someone else's private frequency, or otherwise not usable: clear it and tell the placer.
            clearSignalFrequency(pos, block);
            tellFrequencyRefused(block, newOwner);
            return;
        }
        // find() is empty (deleted, or the list cannot be read right now): keep the saved id, never erase it.
        // The owner's right is checked again whenever a machine actually hears the frequency.
    }

    private void clearSignalFrequency(BlockPos pos, Block<S> block) {
        if (sending(block).isEmpty()) {
            return;
        }
        unregisterSender(pos, block);
        Body<S> body = block.body;
        if (body instanceof Tuned heard) {
            heard.tune("");
        } else if (body instanceof StockBody stock) {
            stock.data = stock.data.withFrequency("");
        }
        save(pos, block);
    }

    private void tellFrequencyRefused(Block<S> block, PlayerId newOwner) {
        if (newOwner != null) {
            block.host.tell(newOwner, "technicalcore.place.frequency_refused");
        }
    }

    /** The same for a block that is only stored data, because its area is not ticking. */
    public static SavedData carry(BlockKind kind, SavedData old, SavedData next) {
        if (old == null || (next != null && kind != BlockKind.LINE)) {
            return next;
        }
        if (next == null) {
            return old;
        }
        Loaded<CableData> from = CableData.FORMAT.read(old);
        Loaded<CableData> into = CableData.FORMAT.read(next);
        if (from.value().isFailure() || into.value().isFailure()) {
            return from.value().isFailure() ? old : next;
        }
        CableData cable = from.value().value();
        CableData other = into.value().value();
        Object power =
                cable.share() > 0 ? old.values().get(POWER) : next.values().get(POWER);
        if (cable.share() > 0
                && other.share() > 0
                && !Objects.equals(power, next.values().get(POWER))) {
            // Kinds do not add up: the line that was there keeps its own.
            return old;
        }
        if (cable.perDegree() > 0 || other.perDegree() > 0) {
            // Adding two shares of heat would make the pipe hotter than either was.
            CableData hotter = degrees(other) > degrees(cable) ? other : cable;
            return CableData.FORMAT
                    .write(new CableData(hotter.share(), cable.closed(), hotter.perDegree()))
                    .with(
                            POWER,
                            hotter == cable
                                    ? old.values().get(POWER)
                                    : next.values().get(POWER));
        }
        long share = Math.addExact(cable.share(), other.share());
        return CableData.FORMAT.write(new CableData(share, cable.closed())).with(POWER, power);
    }

    private static double degrees(CableData data) {
        return data.perDegree() == 0 ? 0 : (double) data.share() / data.perDegree();
    }

    /**
     * What a machine of this shape at this block would find. It takes no place.
     *
     * @param owner who must be allowed to build at every place, null for land nobody claimed
     */
    public Check check(Shape shape, BlockPos main, Face facing, PlayerId owner, Ground ground) {
        Block<S> there = blocks.get(main);
        // Our own machine there is not in its own way.
        long since = there != null && there.body instanceof PlacedBlocks<?>.MachineBody machine ? machine.since : 0;
        return shape.check(main, facing, site(ground, owner, main, since));
    }

    private Site site(Ground ground, PlayerId owner, BlockPos main, long since) {
        // Claims cover whole chunks of 32 blocks, so one question answers for all places of a chunk.
        Map<List<Integer>, Site.Land> chunks = new HashMap<>();
        return new Site() {
            @Override
            public Site.Cell cell(BlockPos at) {
                return ground.cell(at);
            }

            @Override
            public boolean taken(BlockPos at) {
                return holdings.taken(at, main, since);
            }

            @Override
            public Site.Land land(BlockPos at) {
                return chunks.computeIfAbsent(List.of(at.x() >> 5, at.z() >> 5), chunk -> ground.land(owner, at));
            }
        };
    }

    /** Runs every block and line for one step. A block that fails is stopped alone; the others go on. */
    public void step(int millis) {
        ticks++;
        followLists();
        last = last == null ? Step.first(millis) : last.next(millis);
        stepBlocks(sensors);
        stepBlocks(working);
        stepWireless(last);
        for (PowerGrid power : powerGrids()) {
            EnergyLines lines = power.lines();
            for (Line line : power.step(millis)) {
                paused(line, lines.status(line).pausedBy(), pos -> {
                    Line now = lines.lineAt(pos);
                    return now != null && lines.status(now).pausedBy() != null;
                });
            }
        }
        clock += millis;
        // Long past its wait, so it was not tried again: it is gone, or it works now.
        resting.values().removeIf(rest -> clock - rest.until() > 60_000);
        for (Line line : shafts.step(millis, clock)) {
            paused(line, shafts.lines().pausedBy(line), pos -> {
                Line now = shafts.lines().lineAt(pos);
                return now != null && shafts.lines().pausedBy(now) != null;
            });
        }
        for (Line line : stepPipes(millis)) {
            paused(line, pipes.pausedBy(line), pos -> {
                Line now = pipes.lineAt(pos);
                return now != null && pipes.pausedBy(now) != null;
            });
        }
        // Checked after the step: a line that was started again and still fails is paused again by now.
        faults.values().removeIf(fault -> !fault.still().test(fault.at()));
        sinceSave += millis;
        if (sinceSave >= SAVE_MILLIS) {
            saveAll();
        }
        // Only now, because a listener may change the blocks this step was working on.
        List<BlockEvent> news = List.copyOf(happened);
        happened.clear();
        news.forEach(events::publish);
    }

    private List<Line> stepPipes(int millis) {
        steppingPipes = true;
        try {
            return pipes.step(millis, new PipeGrid.Neighbours() {
                @Override
                public boolean failed(BlockPos pos, Face face, Throwable error) {
                    return foreignFailed(pos, face, error);
                }

                @Override
                public Container find(BlockPos pos, Face face) {
                    return beside(pos, face, ContentKind.ITEMS);
                }

                @Override
                public Container find(BlockPos pos, Face face, String cargo) {
                    return beside(pos, face, cargo);
                }
            });
        } finally {
            steppingPipes = false;
        }
    }

    private void stepBlocks(Map<BlockPos, Block<S>> running) {
        for (Map.Entry<BlockPos, Block<S>> entry : List.copyOf(running.entrySet())) {
            Block<S> block = entry.getValue();
            if (block.stoppedBy != null) {
                continue;
            }
            try {
                Object memory = block.memory;
                if (block.body.step(last) | !Objects.equals(block.memory, memory)) {
                    save(entry.getKey(), block);
                }
            } catch (RuntimeException | LinkageError e) {
                block.stoppedBy = e;
                if (reported.add(block.type + e)) {
                    log.error("Stopped " + block.type + " at " + entry.getKey(), e);
                }
                happened.add(new MachineStopped(address(entry.getKey()), block.type, reason(e)));
                save(entry.getKey(), block);
            }
        }
    }

    private record Fault(BlockPos at, String cause, Predicate<BlockPos> still) {}

    private void paused(Line line, Throwable error, Predicate<BlockPos> still) {
        BlockPos pos = Collections.min(line.members());
        // Without its numbers, which change from try to try.
        String cause =
                error.getClass().getName() + String.valueOf(error.getMessage()).replaceAll("\\d+", "#");
        Fault before = faults.put(pos, new Fault(pos, cause, still));
        if (before == null || !before.cause().equals(cause)) {
            log.error("Paused the line at " + pos, error);
        }
        happened.add(new LinePaused(address(pos), blocks.get(pos).type, reason(error)));
    }

    public BlockAddress address(BlockPos pos) {
        return new BlockAddress(world, gridId, pos);
    }

    /** Hands every changed block its data. Also needed right before the server stops. */
    public void saveAll() {
        sinceSave = 0;
        new ArrayList<>(blocks.entrySet()).forEach(entry -> save(entry.getKey(), entry.getValue()));
    }

    /** Hands one block its data, for example right before its area leaves memory. */
    public void save(BlockPos pos) {
        Block<S> block = blocks.get(pos);
        if (block != null) {
            save(pos, block);
        }
    }

    private void save(BlockPos pos, Block<S> block) {
        store(pos, block, dataOf(pos, block));
    }

    private void store(BlockPos pos, Block<S> block, SavedData data) {
        if (Objects.equals(data, block.lastSaved)) {
            return;
        }
        try {
            block.host.save(data);
            block.lastSaved = data;
        } catch (RuntimeException | LinkageError e) {
            log.error("Could not save " + block.type + " at " + pos, e);
        }
    }

    private static SavedData withMemory(SavedData data, Object memory) {
        return data == null ? null : data.with("Memory", memory);
    }

    private SavedData stamped(Block<S> block) {
        SavedData data = withMemory(block.body.data(block.access, block.closed), block.memory);
        if (data != null && block.body instanceof MachineBody machine && machine.since > 0) {
            data = data.with(COMPLETED, machine.since);
        }
        // What is off keeps its data as it was; what is empty may take any kind later.
        return data == null || block.body instanceof Off<S> || !holdsPower(data) ? data : data.with(POWER, block.power);
    }

    /** Keeps what an accepted call wrote. */
    private void remember(BlockPos pos, BlockView view) {
        if (view.memory().written()) {
            blocks.get(pos).memory = view.memory()
                    .read()
                    .map(data -> Map.<String, Object>of("Version", data.version(), "Values", data.values()))
                    .orElse(null);
        }
    }

    @SuppressWarnings("unchecked")
    private static Memory memory(Object saved) {
        if (saved == null) {
            return new Memory();
        }
        Map<?, ?> map = (Map<?, ?>) saved;
        return new Memory(
                new SavedData(((Number) map.get("Version")).intValue(), (Map<String, Object>) map.get("Values")));
    }

    /** Keeps the last good data if the block cannot be written, so one bad item does not cost the rest. */
    private SavedData dataOf(BlockPos pos, Block<S> block) {
        try {
            return stamped(block);
        } catch (RuntimeException | LinkageError e) {
            log.error("Could not save " + block.type + " at " + pos, e);
            return block.lastSaved;
        }
    }

    private Block<S> cable(BlockPos pos, String type, SavedData saved, BlockHost<S> host) {
        Optional<LineType> entry = lists.lines().find(type).filter(line -> carried(line.kind()));
        Optional<CableData> data = saved == null
                ? Optional.of(new CableData(0, Set.of()))
                : understand(pos, BlockKind.LINE, type, CableData.FORMAT, saved);
        Body<S> body = new Off<>(BlockKind.LINE, type, saved, why(entry), null);
        PowerGrid power = entry.map(line -> gridOf(line.kind())).orElse(grid);
        if (!missing(pos, type, entry) && data.isPresent()) {
            LineType line = entry.get();
            boolean hot = PowerKind.HEAT.equals(line.kind());
            Cable cable = new Cable(line.capacity(), line.watts(), line.milliwattsLost());
            power.lines().add(pos, cable, open(data.get().closed()), data.get().shareIn(cable, hot));
            body = new CableBody<>(type, power.lines(), pos, cable, hot ? cable.capacity() : 0);
        }
        Set<Face> closed = data.map(CableData::closed).orElse(Set.of());
        Block<S> block = new Block<>(BlockKind.LINE, type, host, body, Access.NOBODY, closed, saved);
        block.grid = power;
        return block;
    }

    private Block<S> battery(BlockPos pos, String type, SavedData saved, BlockHost<S> host) {
        Optional<MachineBlock<Long>> data = read(pos, BlockKind.STORE, type, MachineFormats.BATTERY, saved, 0L);
        Optional<StoreType> entry = lists.stores().find(type).filter(store -> stored(store.kind()));
        Body<S> body = missing(pos, type, entry) || data.isEmpty()
                ? new Off<>(BlockKind.STORE, type, saved, why(entry), blank(MachineFormats.BATTERY, type, 0L))
                : new BatteryBody<>(
                        type, entry.get(), new Battery(entry.get(), data.get().data()));
        Block<S> block = new Block<>(BlockKind.STORE, type, host, body, accessOf(data), closedOf(data), saved);
        block.grid = entry.map(store -> gridOf(store.kind())).orElse(grid);
        return block;
    }

    private Block<S> user(BlockPos pos, String type, SavedData saved, BlockHost<S> host) {
        // Saved as a battery is: the joules it took and was not yet told of.
        Optional<MachineBlock<Long>> data = read(pos, BlockKind.USER, type, MachineFormats.BATTERY, saved, 0L);
        Optional<UserType> entry = lists.users().find(type).filter(user -> stored(user.kind()));
        Body<S> body = missing(pos, type, entry) || data.isEmpty()
                ? new Off<>(BlockKind.USER, type, saved, why(entry), blank(MachineFormats.BATTERY, type, 0L))
                : new UserBody(pos, type, entry.get(), data.get().data(), host);
        Block<S> block = new Block<>(BlockKind.USER, type, host, body, accessOf(data), closedOf(data), saved);
        block.grid = entry.map(user -> gridOf(user.kind())).orElse(grid);
        return block;
    }

    private Block<S> signalBlock(BlockPos pos, String type, SavedData saved, BlockHost<S> host) {
        Optional<SignalType> entry = lists.signals().find(type);
        if (entry.filter(SignalType::watchesStock).isPresent()) {
            var data = read(pos, BlockKind.SIGNAL, type, StockSensor.FORMAT, saved, StockSensor.EMPTY);
            Body<S> body = data.isEmpty()
                    ? new Off<>(
                            BlockKind.SIGNAL,
                            type,
                            saved,
                            why(entry),
                            blank(StockSensor.FORMAT, type, StockSensor.EMPTY))
                    : new StockBody(pos, type, host, data.get().data());
            return new Block<>(BlockKind.SIGNAL, type, host, body, accessOf(data), closedOf(data), saved);
        }
        // On and off are states of the block itself.
        Optional<MachineBlock<String>> data = read(pos, BlockKind.SIGNAL, type, MachineFormats.SIGNAL, saved, "");
        Body<S> body = missing(pos, type, entry) || data.isEmpty()
                ? new Off<>(BlockKind.SIGNAL, type, saved, why(entry), blank(MachineFormats.SIGNAL, type, ""))
                : new SignalBody(pos, type, entry.get(), host, data.get().data());
        return new Block<>(BlockKind.SIGNAL, type, host, body, accessOf(data), closedOf(data), saved);
    }

    /** How often a collector looks for dropped items: at most twice a second. */
    private static final int COLLECT_MILLIS = 500;

    /** How far a collector looks for dropped items. */
    private static final int COLLECT_RANGE = 4;

    /** How often a sorter looks through chests: at most twice a second. */
    private static final int SORT_MILLIS = 500;

    /** How far a sorter looks for chests holding the same item. */
    private static final int SORT_RANGE = 8;

    /** How many destination chests a sorter looks inside in one step, so one step stays bounded. */
    private static final int SORT_BUDGET = 32;
    /** How often a sorter rescans the 17x17x17 cube for chests: at most once every 5 seconds. */
    private static final int SORT_SCAN_MILLIS = 5_000;

    private Block<S> sorter(BlockPos pos, String type, SavedData saved, BlockHost<S> host) {
        Optional<MachineBlock<Long>> data = read(pos, BlockKind.SORTER, type, MachineFormats.BATTERY, saved, 0L);
        Body<S> body = data.isEmpty()
                ? new Off<>(
                        BlockKind.SORTER, type, saved, why(Optional.of(type)), blank(MachineFormats.BATTERY, type, 0L))
                : new SorterBody(pos, type, host);
        return new Block<>(BlockKind.SORTER, type, host, body, accessOf(data), closedOf(data), saved);
    }

    private Block<S> collector(BlockPos pos, String type, SavedData saved, BlockHost<S> host) {
        Optional<MachineBlock<Long>> data = read(pos, BlockKind.COLLECTOR, type, MachineFormats.BATTERY, saved, 0L);
        Body<S> body = data.isEmpty()
                ? new Off<>(
                        BlockKind.COLLECTOR,
                        type,
                        saved,
                        why(Optional.of(type)),
                        blank(MachineFormats.BATTERY, type, 0L))
                : new CollectorBody(pos, type, host);
        return new Block<>(BlockKind.COLLECTOR, type, host, body, accessOf(data), closedOf(data), saved);
    }

    private final class StockBody implements Body<S> {
        private final BlockPos pos;
        private final String type;
        private final BlockHost<S> host;
        private StockSensor data;

        private Signal said = Signal.UNKNOWN;
        private long readAt;

        private StockBody(BlockPos pos, String type, BlockHost<S> host, StockSensor data) {
            this.pos = pos;
            this.type = type;
            this.host = host;
            this.data = data;
        }

        private StockReading reading() {
            PlayerId owner = access(pos).owner();
            Ground ground = host.ground();
            for (Face face : Face.values()) {
                BlockHost.StockNeighbour found = null;
                try {
                    found = host.stock(face);
                    if (found == null) {
                        continue;
                    }
                    if (found.pos() != null
                            && owner != null
                            && ground != null
                            && ground.claimsReadable()
                            && ground.use(owner, found.pos()) == Site.Land.ALLOWED
                            && allows(owner, found.pos(), found.tank(), false)) {
                        if (found.tank()) {
                            Block<S> target = blocks.get(found.pos());
                            if (target != null && target.body instanceof TankBody tank && target.access.allows(owner)) {
                                Contents contents = contents(tank.tank.cargo(), tank.tank.data(), tank.entry.amount());
                                return reading(face, found, contents.amount(), contents.unit(), contents.perUnit());
                            }
                        } else if (found.items() != null) {
                            long amount = found.items().getAsLong();
                            if (amount >= 0) {
                                return reading(face, found, amount, "", 1);
                            }
                        }
                    }
                } catch (RuntimeException | LinkageError e) {
                    // If a neighbour cannot be read, do not silently switch to the next one.
                }
                return reading(face, found, null, "", 1);
            }
            return reading(null, null, null, "", 1);
        }

        private StockReading reading(
                Face face, BlockHost.StockNeighbour found, Long amount, String unit, long perUnit) {
            return new StockReading(
                    data.low(),
                    data.high(),
                    face,
                    found == null ? null : found.pos(),
                    found != null && found.tank(),
                    amount,
                    unit,
                    perUnit,
                    amount == null ? Signal.UNKNOWN : data.on() ? Signal.ON : Signal.OFF);
        }

        @Override
        public boolean step(Step step) {
            if (clock < readAt) {
                return false;
            }
            readAt = clock + STOCK_MILLIS;
            StockReading now = reading();
            boolean on = data.next(now);
            said = now.amount() == null ? Signal.UNKNOWN : on ? Signal.ON : Signal.OFF;
            host.look(said == Signal.ON);
            if (on == data.on()) {
                return false;
            }
            data = new StockSensor(data.low(), data.high(), on, data.frequency());
            return true;
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            return Readout.simple(BlockKind.SIGNAL, type, access, closed, Readout.State.READY, 0, 0, 0);
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return StockSensor.FORMAT.write(new MachineBlock<>(type, access, closed, data));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            if (data.frequency().isEmpty()) {
                return new Removed<>(List.of(), Optional.empty(), 0);
            }
            return new Removed<>(
                    List.of(),
                    Optional.of(StockSensor.FORMAT.write(new MachineBlock<>(
                            type, Access.NOBODY, Set.of(), StockSensor.EMPTY.withFrequency(data.frequency())))),
                    0);
        }

        @Override
        public boolean empty() {
            return true;
        }
    }

    private final class SignalBody implements Body<S>, Tuned {
        private final BlockPos pos;
        private final String type;
        private final SignalType entry;
        private final BlockHost<S> host;
        private final RuleCalls calls = new RuleCalls(nanos);
        /** Its trouble is logged, until it works again. */
        private boolean troubled;
        /** The ControlCore frequency this switch sends on, or empty for none. Kept in its own save field. */
        private String frequency;

        private SignalBody(BlockPos pos, String type, SignalType entry, BlockHost<S> host, String frequency) {
            this.pos = pos;
            this.type = type;
            this.entry = entry;
            this.host = host;
            this.frequency = frequency;
        }

        @Override
        public String frequency() {
            return frequency;
        }

        @Override
        public void tune(String other) {
            frequency = other;
        }

        private Signal say(Ground ground) {
            if (entry.rule().isEmpty()) {
                return ground.signal(pos);
            }
            BlockView view = view(pos, host);
            try {
                Signal said = calls.ask(() -> entry.rule().get().signal(view));
                troubled = false;
                return said;
            } catch (RuntimeException e) {
                if (!troubled) {
                    troubled = true;
                    log.warn("The signal of " + type + " at " + pos + " cannot be told: " + e);
                }
                return Signal.UNKNOWN;
            } finally {
                CallSurroundings.end(view);
            }
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            return Readout.simple(BlockKind.SIGNAL, type, access, closed, Readout.State.READY, 0, 0, 0);
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return MachineFormats.SIGNAL.write(new MachineBlock<>(type, access, closed, frequency));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            if (frequency.isEmpty()) {
                return new Removed<>(List.of(), Optional.empty(), 0);
            }
            return new Removed<>(
                    List.of(),
                    Optional.of(
                            MachineFormats.SIGNAL.write(new MachineBlock<>(type, Access.NOBODY, Set.of(), frequency))),
                    0);
        }

        @Override
        public boolean empty() {
            return true;
        }
    }

    /** A block that keeps the ControlCore frequency it was set to. */
    private interface Tuned {

        String frequency();

        void tune(String frequency);
    }

    private Block<S> wireless(BlockKind kind, BlockPos pos, String type, SavedData saved, BlockHost<S> host) {
        Optional<MachineBlock<String>> data = read(pos, kind, type, MachineFormats.SIGNAL, saved, "");
        Optional<StoreType> entry = lists.stores().find(type).filter(store -> electric(store.kind()));
        Body<S> body = missing(pos, type, entry) || data.isEmpty()
                ? new Off<>(kind, type, saved, why(entry), blank(MachineFormats.SIGNAL, type, ""))
                : new WirelessBody(kind, type, entry.get(), data.get().data());
        return new Block<>(kind, type, host, body, accessOf(data), closedOf(data), saved);
    }

    /**
     * One end of a wireless link. Its buffer holds at most what its entry says and is never saved, so no crash or
     * reload can copy it.
     */
    private final class WirelessBody implements Body<S>, Tuned, Device {
        private final BlockKind kind;
        private final String type;
        private final StoreType entry;
        private String frequency;
        private long energy;
        /** What its cable may still move in this step. */
        private long allowance;
        /** Steps in a row in which a sender had room and got nothing. */
        private int dry = 2;
        /** Why nothing crosses, as the end of a text key, or empty. */
        private String stopped = "noFrequency";

        private WirelessBody(BlockKind kind, String type, StoreType entry, String frequency) {
            this.kind = kind;
            this.type = type;
            this.entry = entry;
            this.frequency = frequency;
        }

        @Override
        public String frequency() {
            return frequency;
        }

        @Override
        public void tune(String other) {
            frequency = other;
            stopped = other.isEmpty() ? "noFrequency" : "";
        }

        private long room() {
            return Math.max(0, entry.capacity() - energy);
        }

        @Override
        public long demand() {
            return kind == BlockKind.SENDER ? allowance : 0;
        }

        @Override
        public void receive(long joules) {
            dry = 0;
            energy += joules;
            allowance -= joules;
        }

        @Override
        public long offer() {
            return kind == BlockKind.RECEIVER ? allowance : 0;
        }

        @Override
        public void take(long joules) {
            energy -= joules;
            allowance -= joules;
        }

        @Override
        public Device device() {
            return this;
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            Readout.State state = !stopped.isEmpty()
                    ? Readout.State.IDLE
                    : kind == BlockKind.SENDER && energy == 0 && dry >= 2
                            ? Readout.State.NO_POWER
                            : Readout.State.READY;
            Readout shown = Readout.simple(kind, type, access, closed, state, energy, entry.capacity(), entry.watts());
            return stopped.isEmpty() ? shown : shown.withReason("technicalcore.wireless." + stopped);
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return MachineFormats.SIGNAL.write(new MachineBlock<>(type, access, closed, frequency));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            if (frequency.isEmpty()) {
                return new Removed<>(List.of(), Optional.empty(), 0);
            }
            return new Removed<>(
                    List.of(),
                    Optional.of(
                            MachineFormats.SIGNAL.write(new MachineBlock<>(type, Access.NOBODY, Set.of(), frequency))),
                    0);
        }

        @Override
        public boolean empty() {
            return true;
        }
    }

    private record Link(String frequency, PlayerId owner) {}

    private record End<S>(BlockPos pos, Block<S> block, PlacedBlocks<S>.WirelessBody body) {}

    /**
     * Moves what the senders hold to the receivers of the same frequency and owner, then says how much each cable may
     * move in this step. One pass over the loaded ends, so the cost grows with their number only.
     */
    private void stepWireless(Step step) {
        if (wireless.isEmpty()) {
            return;
        }
        Map<Link, List<End<S>>> links = new LinkedHashMap<>();
        wireless.forEach((pos, block) -> {
            WirelessBody body = (WirelessBody) block.body;
            body.dry = body.room() > 0 ? Math.min(2, body.dry + 1) : 0;
            body.allowance = 0;
            body.stopped = body.frequency.isEmpty() ? "noFrequency" : "";
            if (body.stopped.isEmpty()) {
                links.computeIfAbsent(new Link(body.frequency, block.access.owner()), key -> new ArrayList<>())
                        .add(new End<>(pos, block, body));
            }
        });
        links.forEach((link, ends) -> cross(step, link, ends));
    }

    private void cross(Step step, Link link, List<End<S>> ends) {
        Frequency tuned = frequencies().find(link.frequency()).orElse(null);
        if (link.owner() == null || !allowsFrequency(tuned, link.owner())) {
            ends.forEach(end -> end.body().stopped = "notYours");
            return;
        }
        List<End<S>> senders = new ArrayList<>();
        List<End<S>> receivers = new ArrayList<>();
        Set<Line> fed = new HashSet<>();
        for (End<S> end : ends) {
            if (end.body().kind == BlockKind.SENDER) {
                senders.add(end);
                fed.addAll(end.block().grid.linesAt(end.pos()));
            }
        }
        for (End<S> end : ends) {
            if (end.body().kind != BlockKind.RECEIVER) {
                continue;
            }
            if (end.block().grid.linesAt(end.pos()).stream().anyMatch(fed::contains)) {
                end.body().stopped = "sameCable";
            } else {
                receivers.add(end);
            }
        }
        if (senders.isEmpty() || receivers.isEmpty()) {
            ends.stream().filter(end -> end.body().stopped.isEmpty()).forEach(end -> end.body().stopped = "noPartner");
            return;
        }
        int loss = lists.wirelessLoss();
        WirelessTransfer.Moved moved = WirelessTransfer.plan(
                senders.stream().mapToLong(end -> end.body().energy).toArray(),
                receivers.stream().mapToLong(end -> end.body().room()).toArray(),
                loss);
        for (int i = 0; i < senders.size(); i++) {
            senders.get(i).body().energy -= moved.taken()[i];
        }
        for (int i = 0; i < receivers.size(); i++) {
            WirelessBody body = receivers.get(i).body();
            body.energy += moved.given()[i];
            body.allowance = Math.min(step.joules(body.entry.watts()), body.energy);
        }
        // A sender asks only for what a receiver has room for, so a full one leaves the sender's line alone.
        long room = receivers.stream().mapToLong(end -> end.body().room()).sum();
        long held = senders.stream().mapToLong(end -> end.body().energy).sum();
        long[] most = senders.stream()
                .mapToLong(end -> Math.min(
                        step.joules(end.body().entry.watts()), end.body().room()))
                .toArray();
        long wanted = Math.max(0, room * 100 / (100 - loss) - held);
        long[] parts = Shares.split(Math.min(wanted, Arrays.stream(most).sum()), most);
        for (int i = 0; i < senders.size(); i++) {
            senders.get(i).body().allowance = parts[i];
        }
    }

    /**
     * A block that pulls dropped items nearby into its own slots, with no power.
     * It takes only items lying where its owner may build, and takes nothing without an owner.
     */
    private final class CollectorBody implements Body<S> {

        private final BlockPos pos;
        private final String type;
        private final BlockHost<S> host;
        /** Next clock value at which it may look again. */
        private long nextCollect;

        private CollectorBody(BlockPos pos, String type, BlockHost<S> host) {
            this.pos = pos;
            this.type = type;
            this.host = host;
        }

        @Override
        public boolean step(Step step) {
            if (clock < nextCollect) {
                return false;
            }
            nextCollect = clock + COLLECT_MILLIS;

            PlayerId owner = access(pos).owner();
            if (owner == null) {
                return false;
            }

            Ground ground = host.ground();
            if (ground == null || !ground.claimsReadable()) {
                return false;
            }

            boolean took = false;
            for (BlockHost.Lying item : host.lying(COLLECT_RANGE)) {
                // Asked about where the item lies, not where the collector stands.
                if (ground.land(owner, item.at()) == Site.Land.ALLOWED) {
                    took |= item.take();
                }
            }
            return took;
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            return Readout.simple(BlockKind.COLLECTOR, type, access, closed, Readout.State.READY, 0, 0, 0);
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return MachineFormats.BATTERY.write(new MachineBlock<>(type, access, closed, 0L));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), Optional.empty(), 0);
        }

        @Override
        public boolean empty() {
            return host.slots().stored() == 0;
        }
    }

    /**
     * A block that moves items from touching chests to nearby chests that already hold the same item, with no power.
     * A chest touching any sorter is never a destination, so two sorters can never pass an item back and forth.
     */
    private final class SorterBody implements Body<S> {

        private final BlockPos pos;
        private final String type;
        private final BlockHost<S> host;
        /** Next clock value at which it may look again. */
        private long nextSort;
        /** Index in the destination list where the last step stopped, so the search goes on from there. */
        private int cursor;
        /** Chest positions from the last scan, looked up again each step. */
        private List<BlockPos> scanned = List.of();
        /** Next clock value at which it may scan for chests again. */
        private long nextScan;

        private SorterBody(BlockPos pos, String type, BlockHost<S> host) {
            this.pos = pos;
            this.type = type;
            this.host = host;
        }

        @Override
        public boolean step(Step step) {
            if (clock < nextSort) {
                return false;
            }
            nextSort = clock + SORT_MILLIS;

            PlayerId owner = access(pos).owner();
            if (owner == null) {
                return false;
            }

            Ground ground = host.ground();
            if (ground == null || !ground.claimsReadable()) {
                return false;
            }

            Map<BlockPos, BlockHost.Neighbour> sources = new LinkedHashMap<>();
            for (Face face : Face.values()) {
                BlockHost.Neighbour side = host.chestAt(pos.next(face));
                if (side != null && ground.land(owner, side.pos()) == Site.Land.ALLOWED) {
                    sources.put(side.pos(), side);
                }
            }
            boolean hasItem = false;
            for (BlockHost.Neighbour source : sources.values()) {
                for (int slot = 0; slot < source.container().slots(); slot++) {
                    if (source.container().offered(slot) != null) {
                        hasItem = true;
                        break;
                    }
                }
            }
            if (!hasItem) {
                return false;
            }

            Set<BlockPos> touching = touchingSorters();

            List<BlockHost.Neighbour> chests = positions().stream()
                    .filter(at -> !touching.contains(at))
                    .map(host::chestAt)
                    .filter(chest -> chest != null && ground.land(owner, chest.pos()) == Site.Land.ALLOWED)
                    .toList();

            boolean moved = false;
            for (BlockHost.Neighbour side : sources.values()) {
                Container source = side.container();
                for (int slot = 0; slot < source.slots(); slot++) {
                    String id = source.offered(slot);
                    if (id == null) {
                        continue;
                    }
                    for (BlockHost.Neighbour candidate : chests) {
                        Container into = candidate.container();
                        if (!holds(into, id)) {
                            continue;
                        }
                        if (source.move(slot, 64, into) > 0) {
                            moved = true;
                        }
                    }
                }
            }
            return moved;
        }

        /** The next few of the kept positions; the whole cube is rescanned at most once every 5 seconds. */
        private List<BlockPos> positions() {
            if (clock >= nextScan) {
                nextScan = clock + SORT_SCAN_MILLIS;
                scanned = host.chests(SORT_RANGE).stream()
                        .map(BlockHost.Neighbour::pos)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList();
            }
            if (scanned.isEmpty()) {
                return List.of();
            }
            int start = cursor % scanned.size();
            int count = Math.min(SORT_BUDGET, scanned.size());
            cursor = (start + count) % scanned.size();
            return IntStream.range(0, count)
                    .mapToObj(i -> scanned.get((start + i) % scanned.size()))
                    .toList();
        }

        /**
         * The chests touching this or any other loaded sorter near enough to matter. None is ever a destination.
         * The margin covers chests of more than one cell.
         */
        private Set<BlockPos> touchingSorters() {
            Set<BlockPos> touching = new HashSet<>();
            int near = SORT_RANGE + 3;
            working.forEach((at, block) -> {
                if (block.kind != BlockKind.SORTER
                        || Math.abs(at.x() - pos.x()) > near
                        || Math.abs(at.y() - pos.y()) > near
                        || Math.abs(at.z() - pos.z()) > near) {
                    return;
                }
                for (Face face : Face.values()) {
                    BlockHost.Neighbour side = host.chestAt(at.next(face));
                    if (side != null) {
                        touching.add(side.pos());
                    }
                }
            });
            return touching;
        }

        private boolean holds(Container chest, String id) {
            for (int slot = 0; slot < chest.slots(); slot++) {
                if (id.equals(chest.offered(slot))) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            return Readout.simple(BlockKind.SORTER, type, access, closed, Readout.State.READY, 0, 0, 0);
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return MachineFormats.BATTERY.write(new MachineBlock<>(type, access, closed, 0L));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), Optional.empty(), 0);
        }

        @Override
        public boolean empty() {
            return true;
        }
    }

    private Block<S> digger(BlockPos pos, String type, SavedData saved, BlockHost<S> host) {
        // Saved as a battery is: the joules it holds.
        Optional<MachineBlock<Long>> data = read(pos, BlockKind.DIGGER, type, MachineFormats.BATTERY, saved, 0L);
        Optional<DiggerType> entry = lists.diggers().find(type).filter(digger -> stored(digger.kind()));
        Body<S> body = missing(pos, type, entry) || data.isEmpty()
                ? new Off<>(BlockKind.DIGGER, type, saved, why(entry), blank(MachineFormats.BATTERY, type, 0L))
                : new DiggerBody(pos, type, entry.get(), data.get().data(), host);
        Block<S> block = new Block<>(BlockKind.DIGGER, type, host, body, accessOf(data), closedOf(data), saved);
        block.grid = entry.map(digger -> gridOf(digger.kind())).orElse(grid);
        return block;
    }

    /**
     * Makes the block changes our breakers and placers are ready for. Call it on the world's thread outside the step,
     * because a block cannot be changed inside one.
     *
     * @param room what the limit still allows; machines it leaves out are first the next time
     */
    @SuppressWarnings("unchecked")
    public void changeBlocks(BlockChanger<S> changer, ChangeLimit.Room room) {
        List<Map.Entry<BlockPos, Block<S>>> all = List.copyOf(diggers.entrySet());
        for (int i = 0; i < all.size(); i++) {
            int index = (turn + i) % all.size();
            if (!room.left()) {
                turn = index;
                return;
            }
            Map.Entry<BlockPos, Block<S>> entry = all.get(index);
            Block<S> block = entry.getValue();
            if (block.stoppedBy != null || !(block.body instanceof PlacedBlocks<?>.DiggerBody digger)) {
                continue;
            }
            if (((PlacedBlocks<S>.DiggerBody) digger).change(changer, block, room)) {
                save(entry.getKey(), block);
            }
        }
    }

    /** @return whether a breaker or placer is ready, so that {@link #changeBlocks} has something to do */
    public boolean waitingToChange() {
        return diggers.values().stream()
                .anyMatch(block -> block.stoppedBy == null
                        && block.body instanceof PlacedBlocks<?>.DiggerBody digger
                        && digger.ready);
    }

    private static String modOf(String type) {
        return type.substring(0, Math.max(0, type.indexOf(':')));
    }

    /** Breaks or places one block in front of it, or where its rule says, at most once a second. */
    private final class DiggerBody implements Body<S> {
        private static final int MILLIS = 1_000;
        private static final int LONGEST_WAIT = 60_000;
        /** Output slots a break needs free, so that a rare drop is never rolled again. */
        private static final int DROP_SLOTS = 3;

        private final BlockPos pos;
        private final String type;
        private final DiggerType entry;
        private final BlockHost<S> host;
        private final RuleCalls calls = new RuleCalls(nanos);
        private long energy;
        private long allowed;
        private long allowedRest;
        private int untilNext = MILLIS;
        private int wait = MILLIS;
        private boolean ready;
        /** Its trouble is logged, until it works again. */
        private boolean troubled;

        private DiggerRule.Dig dig;
        private String reason = "";

        /** Steps in a row in which it was short of power and got none; two mean it has no power. */
        private int dry = 2;

        private final Device taking = new Device() {
            @Override
            public long demand() {
                return Math.min(entry.joules() - Math.min(energy, entry.joules()), allowed);
            }

            @Override
            public void receive(long joules) {
                dry = 0;
                energy += joules;
                allowed -= joules;
            }
        };

        private DiggerBody(BlockPos pos, String type, DiggerType entry, long energy, BlockHost<S> host) {
            this.pos = pos;
            this.type = type;
            this.entry = entry;
            this.energy = energy;
            this.host = host;
        }

        @Override
        public boolean step(Step step) {
            long thousandths = entry.watts() * step.millis() + allowedRest;
            allowed = thousandths / 1_000;
            allowedRest = thousandths % 1_000;
            untilNext = Math.max(0, untilNext - step.millis());
            dry = energy < entry.joules() ? Math.min(2, dry + 1) : 0;
            if (!ready && untilNext == 0 && energy >= entry.joules()) {
                entry.rule().ifPresent(this::ask);
                ready = true;
            }
            return false;
        }

        private void ask(DiggerRule rule) {
            BlockView view = view(pos, host);
            try {
                dig = calls.ask(() -> rule.choose(view));
                int reach = DiggerRule.REACH;
                if (dig == null
                        || Math.abs(dig.x()) > reach
                        || Math.abs(dig.y()) > reach
                        || Math.abs(dig.z()) > reach
                        || dig.because().isEmpty() && dig.x() == 0 && dig.y() == 0 && dig.z() == 0) {
                    throw new DomainException("A digger rule names a place at most " + reach + " blocks away");
                }
                remember(pos, view);
            } finally {
                CallSurroundings.end(view);
            }
        }

        /** @return whether something worth saving changed */
        private boolean change(BlockChanger<S> changer, Block<S> block, ChangeLimit.Room room) {
            if (!ready) {
                return false;
            }
            PlayerId owner = block.access.owner();
            if (owner == null) {
                return idle("technicalcore.reason.no_owner");
            }
            if (dig != null && !dig.because().isEmpty()) {
                reason = dig.because();
                again(MILLIS);
                return false;
            }
            BlockPos at = dig == null
                    ? pos.next(block.facing)
                    : new BlockPos(pos.x() + dig.x(), pos.y() + dig.y(), pos.z() + dig.z());
            try {
                return entry.action() == DiggerType.Action.BREAK
                        ? breakAt(changer, owner, at, room)
                        : placeAt(changer, owner, at, room);
            } catch (RuntimeException | LinkageError e) {
                // Only the change itself can leave the world unclear, and it is guarded where it is made.
                troubled("could not check the block at " + at, e);
                return false;
            }
        }

        /** Nothing was changed: it costs nothing and is tried again later. */
        private void troubled(String what, Throwable e) {
            if (!troubled) {
                troubled = true;
                log.warn(type + " at " + pos + " " + what + ": " + e);
            }
            reason = "technicalcore.reason.refused";
            waitLonger();
        }

        /** What happened is unknown, so nothing is given back. */
        private void unknown(BlockPos at, Throwable e) {
            log.error(type + " at " + pos + " could not tell whether the block at " + at + " changed", e);
            energy -= Math.min(energy, entry.joules());
            refused(at);
        }

        /** @return why this machine may not touch these places, or null */
        private String barred(BlockChanger<S> changer, PlayerId owner, Set<BlockPos> cells) {
            if (!changer.claimsReadable()) {
                return "technicalcore.reason.claims_unreadable";
            }
            for (BlockPos cell : cells) {
                if (cell.x() >> 5 != pos.x() >> 5 || cell.z() >> 5 != pos.z() >> 5) {
                    return "technicalcore.reason.other_chunk";
                }
                if (!changer.owns(owner, cell)) {
                    return "technicalcore.reason.not_your_claim";
                }
            }
            return null;
        }

        private boolean breakAt(BlockChanger<S> changer, PlayerId owner, BlockPos at, ChangeLimit.Room room) {
            // The claim and the chunk come first, so that nothing is even read elsewhere.
            String barred = barred(changer, owner, Set.of(at));
            if (barred != null) {
                return idle(barred);
            }
            BlockChanger.Look look = changer.look(at);
            String why = switch (look.spot()) {
                case EMPTY -> "technicalcore.reason.nothing_there";
                case KEPT -> "technicalcore.reason.kept_block";
                case SUPPORTS -> "technicalcore.reason.supports_block";
                case NOT_LOADED -> "technicalcore.reason.not_loaded";
                case BLOCK -> barred(changer, owner, look.cells());
            };
            if (why != null) {
                return idle(why);
            }
            if (host.freeOutputs() < DROP_SLOTS) {
                return idle("technicalcore.reason.no_room");
            }
            if (!room.take()) {
                return false;
            }
            Result<BlockChanger.Break<S>> prepared = changer.prepareBreak(modOf(type), owner, pos, at);
            if (prepared.isFailure()) {
                // Busy leaves it ready, for the next tick.
                if (!prepared.error().code().equals(BlockChanger.BUSY)) {
                    refused(at);
                }
                return false;
            }
            if (!host.slots().fits(prepared.value().preview())) {
                return idle("technicalcore.reason.no_room");
            }
            Result<List<S>> broken;
            try {
                broken = prepared.value().finish();
            } catch (RuntimeException | LinkageError e) {
                unknown(at, e);
                return true;
            }
            if (broken.isFailure()) {
                refused(at);
                return false;
            }
            done();
            try {
                if (!host.slots().add(broken.value())) {
                    log.warn(type + " at " + pos + " lost the drops of " + at + ": they did not fit");
                }
            } catch (RuntimeException | LinkageError e) {
                log.error(type + " at " + pos + " lost the drops of " + at, e);
            }
            return true;
        }

        private boolean placeAt(BlockChanger<S> changer, PlayerId owner, BlockPos at, ChangeLimit.Room room) {
            String barred = barred(changer, owner, Set.of(at));
            if (barred != null) {
                return idle(barred);
            }
            S item = null;
            String block = null;
            for (S stack : host.inputStacks()) {
                Optional<String> found = changer.placeable(stack);
                if (found.isPresent()) {
                    item = items.withCount(stack, 1);
                    block = found.get();
                    break;
                }
            }
            if (item == null) {
                return idle("technicalcore.reason.nothing_to_place");
            }
            Set<BlockPos> cells = changer.cells(at, block);
            for (BlockPos cell : cells) {
                String why = barred(changer, owner, Set.of(cell));
                if (why == null) {
                    BlockChanger.Spot spot = changer.look(cell).spot();
                    why = spot == BlockChanger.Spot.EMPTY
                            ? null
                            : spot == BlockChanger.Spot.NOT_LOADED
                                    ? "technicalcore.reason.not_loaded"
                                    : "technicalcore.reason.occupied";
                }
                if (why != null) {
                    return idle(why);
                }
            }
            if (!room.take() || !host.slots().take(List.of(item))) {
                return false;
            }
            Result<Void> placed;
            try {
                placed = changer.place(modOf(type), owner, pos, at, block);
            } catch (RuntimeException | LinkageError e) {
                return lookAgain(changer, at, cells, item, e);
            }
            if (placed.isFailure()) {
                giveBack(item, at);
                if (!placed.error().code().equals(BlockChanger.BUSY)) {
                    refused(at);
                }
                return false;
            }
            done();
            return true;
        }

        /** After a place threw: every place was empty just before, so what is there now tells what happened. */
        private boolean lookAgain(BlockChanger<S> changer, BlockPos at, Set<BlockPos> cells, S item, Throwable thrown) {
            List<BlockChanger.Spot> spots;
            try {
                spots = cells.stream().map(cell -> changer.look(cell).spot()).toList();
            } catch (RuntimeException | LinkageError e) {
                thrown.addSuppressed(e);
                unknown(at, thrown);
                return true;
            }
            if (spots.contains(BlockChanger.Spot.NOT_LOADED)) {
                unknown(at, thrown);
                return true;
            }
            if (spots.stream().allMatch(BlockChanger.Spot.EMPTY::equals)) {
                giveBack(item, at);
                troubled("could not place at " + at, thrown);
                return false;
            }
            log.warn(type + " at " + pos + " placed at " + at + " and then failed: " + thrown);
            done();
            return true;
        }

        private void giveBack(S item, BlockPos at) {
            if (!host.returnItem(item)) {
                log.warn(type + " at " + pos + " lost an item it could not place at " + at);
            }
        }

        private boolean idle(String why) {
            troubled = false;
            reason = why;
            again(MILLIS);
            return false;
        }

        private void refused(BlockPos at) {
            if (!reason.equals("technicalcore.reason.refused")) {
                log.info("The block change of " + type + " at " + pos + " was refused at " + at);
                reason = "technicalcore.reason.refused";
            }
            waitLonger();
        }

        private void waitLonger() {
            wait = Math.min(wait * 2, LONGEST_WAIT);
            again(wait);
        }

        private void done() {
            troubled = false;
            energy -= Math.min(energy, entry.joules());
            reason = "";
            wait = MILLIS;
            again(MILLIS);
        }

        private void again(int millis) {
            ready = false;
            untilNext = millis;
        }

        @Override
        public Readout readout(Access access, Set<Face> closed) {
            return Readout.simple(
                            BlockKind.DIGGER,
                            type,
                            access,
                            closed,
                            dry >= 2 && energy < entry.joules() ? Readout.State.NO_POWER : Readout.State.READY,
                            energy,
                            entry.joules(),
                            entry.watts())
                    .withReason(reason);
        }

        @Override
        public Device device() {
            return taking;
        }

        @Override
        public SavedData data(Access access, Set<Face> closed) {
            return MachineFormats.BATTERY.write(new MachineBlock<>(type, access, closed, energy));
        }

        @Override
        public Removed<S> breakUp(BlockPos pos) {
            return new Removed<>(List.of(), Optional.empty(), energy);
        }

        @Override
        public boolean empty() {
            return energy == 0;
        }
    }

    private Block<S> source(BlockPos pos, String type, SavedData saved, Face facing, BlockHost<S> host) {
        Optional<MachineBlock<GeneratorData>> data =
                read(pos, BlockKind.SOURCE, type, MachineFormats.GENERATOR, saved, new GeneratorData(0, 0, 0));
        Optional<SourceType> entry = lists.sources()
                .find(type)
                .filter(source -> carried(source.kind()) || PowerKind.ROTATION.equals(source.kind()));
        Body<S> body = new Off<>(
                BlockKind.SOURCE,
                type,
                saved,
                why(entry),
                blank(MachineFormats.GENERATOR, type, new GeneratorData(0, 0, 0)));
        if (!missing(pos, type, entry) && data.isPresent()) {
            SourceType known = entry.get();
            GeneratorData inside = data.get().data();
            Generator fire = new Generator(
                    known.capacity(),
                    known.watts() / known.speed(),
                    inside,
                    known.celsius(),
                    known.fuelTank(),
                    liquid -> lists.heatingValue(liquid) > 0);
            fire.burnFaster(known.speed());
            GivenShare share = known.pressMillis() > 0
                    ? new Crank(known.pressMillis())
                    : known.rule()
                            .filter(rule -> !known.burns())
                            .map(rule -> new AskedShare(
                                    remembering(pos, rule)::share, () -> view(pos, host), SOURCE_MILLIS, nanos))
                            .orElse(null);
            Burner burner = known.burns()
                    ? new Burner(
                            remembering(pos, known.rule().orElseThrow()),
                            known.watts(),
                            SOURCE_MILLIS,
                            () -> view(pos, host),
                            host,
                            nanos)
                    : null;
            if (carried(known.kind())) {
                body = new GeneratorBody<>(type, known, host, fire, share, burner, fuelTank(fire));
            } else if (share == null) {
                body = new EngineBody<>(
                        type, known, facing, host, new FuelEngine(known.engine(facing), fire), burner, fuelTank(fire));
            } else {
                body = new ShareEngineBody<>(
                        type, known, facing, inside, new ShareMotor(known.force(), known.pressMillis() > 0), share);
            }
        }
        Block<S> block = new Block<>(BlockKind.SOURCE, type, host, body, accessOf(data), closedOf(data), saved);
        block.grid = entry.map(source -> gridOf(source.kind())).orElse(grid);
        return block;
    }

    private SourceRule remembering(BlockPos pos, SourceRule rule) {
        return new SourceRule() {
            @Override
            public Share share(BlockView view) {
                Share share = Objects.requireNonNull(rule.share(view), "The answer of the addon");
                remember(pos, view);
                return share;
            }

            @Override
            public Optional<Fuel> nextFuel(BlockView view) {
                Optional<Fuel> fuel = Objects.requireNonNull(rule.nextFuel(view), "The answer of the addon");
                remember(pos, view);
                return fuel;
            }
        };
    }

    private BlockView view(BlockPos pos, BlockHost<S> host) {
        Block<S> block = blocks.get(pos);
        int tier = 1;
        Map<String, Integer> upgrades = new LinkedHashMap<>();
        if (block.body instanceof MachineBody body) {
            tier = body.machine.data().tier();
            for (S upgrade : body.machine.data().upgrades()) {
                String item = items.id(upgrade);
                lists.upgrades().all().values().stream()
                        .filter(known -> known.item().equals(item))
                        .findFirst()
                        .ifPresent(known ->
                                known.changes().forEach((value, by) -> upgrades.merge(value, by, Integer::sum)));
            }
        }
        return new BlockView(
                address(pos),
                access(pos).owner(),
                new CallSurroundings(host.around(), lists.sunlight(world, nanos)),
                host.items(),
                tier,
                Map.copyOf(upgrades),
                memory(block.memory));
    }

    private static boolean electric(String kind) {
        return PowerKind.ELECTRICITY.equals(kind);
    }

    /** @return whether lines carry this kind of power */
    private boolean carried(String kind) {
        return stored(kind) || PowerKind.HEAT.equals(kind);
    }

    /** @return whether stores and users can hold this kind: heat rests only in its pipes */
    private boolean stored(String kind) {
        // Our two other kinds are what their id says, whatever entry an addon puts under it.
        if (PowerKind.HEAT.equals(kind) || PowerKind.ROTATION.equals(kind)) {
            return false;
        }
        return electric(kind) || lists.powerKinds().find(kind).isPresent();
    }

    private List<PowerGrid> powerGrids() {
        List<PowerGrid> all = new ArrayList<>(List.of(grid, heat));
        all.addAll(kinds.values());
        return all;
    }

    private PowerGrid gridOf(String kind) {
        if (PowerKind.HEAT.equals(kind)) {
            return heat;
        }
        if (electric(kind)) {
            return grid;
        }
        // Asked each time, so that a replaced kind shares by its new rule.
        return kinds.computeIfAbsent(kind, id -> {
            // A count of slow calls for each kind, so that one slow kind never pauses another.
            RuleCalls calls = new RuleCalls(nanos);
            return PowerGrid.of((load, stored, capacity, limit) -> calls.ask(
                    () -> lists.powerKinds().find(id).orElseThrow().rule().share(load, stored, capacity, limit)));
        });
    }

    private static <S> Block<S> part(BlockKind kind, String type, Part part, BlockHost<S> host) {
        return new Block<>(kind, type, host, new PartBody<>(kind, type, part), Access.NOBODY, Set.of(), null);
    }

    private Block<S> converter(BlockPos pos, String type, SavedData saved, Face facing, BlockHost<S> host) {
        Optional<MachineBlock<ConverterSave>> data =
                read(pos, BlockKind.CONVERTER, type, ConverterSave.FORMAT, saved, ConverterSave.NEW);
        Optional<ConverterType> entry = lists.converters()
                .find(type)
                .filter(converter -> stored(converter.kind()) && (converter.to() == null || stored(converter.to())));
        Body<S> body;
        if (missing(pos, type, entry) || data.isEmpty()) {
            body = new Off<>(
                    BlockKind.CONVERTER, type, saved, why(entry), blank(ConverterSave.FORMAT, type, ConverterSave.NEW));
        } else if (!fits(entry.get(), data.get().data())) {
            log.warn(type + " at " + pos + " stays off and keeps its data: its entry can no longer hold what is in it");
            body = new Off<>(
                    BlockKind.CONVERTER,
                    type,
                    saved,
                    Readout.State.UNREADABLE,
                    blank(ConverterSave.FORMAT, type, ConverterSave.NEW),
                    "technicalcore.converter.shapeChanged");
        } else {
            body = converterBody(pos, type, entry.get(), facing, data.get().data(), host);
        }
        Block<S> block = new Block<>(BlockKind.CONVERTER, type, host, body, accessOf(data), closedOf(data), saved);
        block.grid = body.neededCelsius() > 0
                ? heat
                : entry.map(known -> gridOf(known.kind())).orElse(grid);
        if (body.second() != null) {
            block.second = entry.get().to() == null ? heat : gridOf(entry.get().to());
        }
        return block;
    }

    /** Whether this shape has a place for everything saved, so that nothing is erased at the next save. */
    private static boolean fits(ConverterType entry, ConverterSave save) {
        boolean boiler = entry.gas() != null && entry.celsius() > 0;
        if (boiler
                ? save.data().energy() > 0 || save.opened() > 0
                : !save.liquid().equals(TankData.EMPTY) || save.heat() > 0) {
            return false;
        }
        return entry.gas() != null || save.gas().equals(TankData.EMPTY) && save.opened() == 0;
    }

    private Body<S> converterBody(
            BlockPos pos, String type, ConverterType entry, Face facing, ConverterSave saved, BlockHost<S> host) {
        AskedShare share = entry.rule()
                .map(rule -> new AskedShare(
                        view -> {
                            Share given = Objects.requireNonNull(rule.share(view), "The answer of the addon");
                            remember(pos, view);
                            return given;
                        },
                        () -> view(pos, host),
                        CONVERTER_MILLIS,
                        nanos))
                .orElse(null);
        if (entry.gas() != null) {
            return entry.celsius() > 0
                    ? new BoilerBody(type, entry, saved, share)
                    : new SteamEngineBody(type, entry, facing, saved, share);
        }
        return entry.celsius() > 0 || entry.to() != null
                ? new HeaterBody<>(type, entry, saved.data(), share)
                : new ConverterBody<>(type, entry, facing, saved, share);
    }

    private Block<S> fuse(BlockPos pos, String type, SavedData saved, Face facing, BlockHost<S> host) {
        BlockKind kind = BlockKind.FUSE;
        Optional<MachineBlock<FuseSave>> data = read(pos, kind, type, FuseSave.FORMAT, saved, FuseSave.CLOSED);
        Body<S> body = data.isEmpty()
                ? new Off<>(kind, type, saved, Readout.State.UNREADABLE, null)
                : new FuseBody<>(
                        type, Part.shaft(Part.Axis.of(facing)), host, data.get().data());
        return new Block<>(kind, type, host, body, accessOf(data), closedOf(data), saved);
    }

    private Block<S> pipe(BlockPos pos, String type, SavedData saved, BlockHost<S> host) {
        Optional<MachineBlock<PipeSave>> data = read(pos, BlockKind.PIPE, type, PipeSave.FORMAT, saved, PipeSave.NEW);
        Optional<PipeType> entry = lists.pipes().find(type);
        Body<S> body = missing(pos, type, entry) || data.isEmpty()
                ? new Off<>(BlockKind.PIPE, type, saved, why(entry), blank(PipeSave.FORMAT, type, PipeSave.NEW))
                : new PipeBody<>(type, entry.get(), data.get().data());
        return new Block<>(BlockKind.PIPE, type, host, body, accessOf(data), closedOf(data), saved);
    }

    private Block<S> tank(BlockPos pos, String type, SavedData saved, BlockHost<S> host) {
        Optional<MachineBlock<TankData>> data = read(pos, BlockKind.TANK, type, TankData.FORMAT, saved, TankData.EMPTY);
        Optional<TankType> entry = lists.tanks().find(type);
        Body<S> body = missing(pos, type, entry) || data.isEmpty()
                ? new Off<>(BlockKind.TANK, type, saved, why(entry), blank(TankData.FORMAT, type, TankData.EMPTY))
                : new TankBody(
                        type,
                        entry.get(),
                        new Tank(
                                entry.get().kind(),
                                entry.get().amount(),
                                data.get()
                                        .data()
                                        .priced(lists.energyValue(
                                                data.get().data().content()))));
        return new Block<>(BlockKind.TANK, type, host, body, accessOf(data), closedOf(data), saved);
    }

    private Block<S> bigTank(BlockPos pos, String type, SavedData saved, BlockHost<S> host) {
        BlockKind kind = BlockKind.BIG_TANK;
        Optional<MachineBlock<BigTankSave>> data = read(pos, kind, type, BigTankSave.FORMAT, saved, EMPTY_BIG_TANK);
        Optional<TankType> entry = lists.tanks().find(OwnBlocks.TANK);
        Body<S> body = entry.isEmpty() || data.isEmpty()
                ? new Off<>(kind, type, saved, why(entry), blank(BigTankSave.FORMAT, type, EMPTY_BIG_TANK))
                : new BigTankBody(pos, type, data.get().data(), entry.get().amount());
        return new Block<>(kind, type, host, body, accessOf(data), closedOf(data), saved);
    }

    private Block<S> tankCasing(BlockPos pos, String type, SavedData saved, BlockHost<S> host) {
        BlockKind kind = BlockKind.BIG_TANK_CASING;
        Optional<MachineBlock<Integer>> data = read(pos, kind, type, CASING_SAVE, saved, 0);
        Body<S> body = data.isEmpty()
                ? new Off<>(kind, type, saved, Readout.State.UNREADABLE, blank(CASING_SAVE, type, 0))
                : new TankCasing<>(type);
        return new Block<>(kind, type, host, body, accessOf(data), Set.of(), saved);
    }

    /** A machine without its addon still gives back what is inside it, so it is not simply off. */
    private Block<S> machine(BlockPos pos, String type, SavedData saved, BlockHost<S> host, Face facing) {
        Optional<MachineBlock<MachineData<S>>> data = read(
                pos,
                BlockKind.MACHINE,
                type,
                machineFormat,
                saved,
                new MachineData<>(1, List.of(), List.of(), 0, List.of()));
        Optional<MachineType> entry = lists.machines().find(type).filter(found -> carried(found.power()));
        boolean missing = missing(pos, type, entry);
        Body<S> body = new Off<>(BlockKind.MACHINE, type, saved, why(entry), null);
        if (data.isPresent()) {
            MachineData<S> inside = data.get().data();
            boolean misfit = !missing && !fits(entry.get(), inside);
            if (misfit) {
                log.warn(
                        type + " at " + pos + " stays off and keeps its data: its entry has no tank for what is in it");
            }
            boolean off = missing || misfit;
            MachineBody machine = new MachineBody(
                    pos,
                    type,
                    host,
                    facing,
                    off ? null : entry.get(),
                    off
                            ? Machine.withoutType(inside)
                            : new Machine<>(entry.get().tier(inside.tier()).capacity(), inside));
            if (!off) {
                String power = entry.get().power();
                // Heat and the power of an addon pay for no contents, and an addon's does not turn into heat.
                machine.machine.pays(electric(power), electric(power) || PowerKind.HEAT.equals(power));
            }
            machine.misfit = misfit;
            body = machine;
        }
        Block<S> block = new Block<>(BlockKind.MACHINE, type, host, body, accessOf(data), closedOf(data), saved);
        block.grid = entry.map(found -> gridOf(found.power())).orElse(grid);
        if (body.second() != null) {
            block.second = heat;
        }
        return block;
    }

    private static <S> boolean fits(MachineType entry, MachineData<S> data) {
        return data.tanks().stream().allMatch(stored -> {
            List<MachineType.TankSlot> side = entry.tanks().stream()
                    .filter(slot -> slot.input() == stored.input())
                    .toList();
            return stored.index() < side.size()
                    && side.get(stored.index()).kind().equals(stored.kind());
        });
    }

    private static <D> BiFunction<Access, Set<Face>, SavedData> blank(
            SaveFormat<MachineBlock<D>> format, String type, D fresh) {
        return (access, closed) -> format.write(new MachineBlock<>(type, access, closed, fresh));
    }

    private static Access accessOf(Optional<? extends MachineBlock<?>> data) {
        return data.isPresent() ? data.get().access() : Access.UNREADABLE;
    }

    private static Set<Face> closedOf(Optional<? extends MachineBlock<?>> data) {
        return data.isPresent() ? data.get().closed() : Set.of();
    }

    private static Set<Face> open(Set<Face> closed) {
        Set<Face> open = EnumSet.allOf(Face.class);
        open.removeAll(closed);
        return open;
    }

    private <D> Optional<MachineBlock<D>> read(
            BlockPos pos, BlockKind kind, String type, SaveFormat<MachineBlock<D>> format, SavedData saved, D fresh) {
        return saved == null
                ? Optional.of(new MachineBlock<>(type, Access.NOBODY, fresh))
                : understand(pos, kind, type, format, saved);
    }

    private <T> Optional<T> understand(
            BlockPos pos, BlockKind kind, String type, SaveFormat<T> format, SavedData saved) {
        Loaded<T> loaded = format.read(saved);
        if (loaded.value().isFailure()) {
            log.warn(type + " at " + pos + " stays off and keeps its data: "
                    + loaded.value().error().description());
            return Optional.empty();
        }
        // A type nothing adds any more was renamed: the data is taken over, and written as this type next time.
        if (loaded.value().value() instanceof MachineBlock<?> block
                && !type.equals(block.type())
                && entryOf(kind, block.type()) != null) {
            log.warn(type + " at " + pos + " stays off and keeps its data: it was saved by " + block.type());
            return Optional.empty();
        }
        return Optional.of(loaded.value().value());
    }

    private static Readout.State why(Optional<?> entry) {
        return entry.isEmpty() ? Readout.State.TYPE_MISSING : Readout.State.UNREADABLE;
    }

    private boolean missing(BlockPos pos, String type, Optional<?> entry) {
        if (entry.isEmpty()) {
            log.warn(type + " at " + pos + " stays off: no installed mod adds it");
        }
        return entry.isEmpty();
    }
}
