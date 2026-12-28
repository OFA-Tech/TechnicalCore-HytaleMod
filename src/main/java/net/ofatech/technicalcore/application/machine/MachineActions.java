package net.ofatech.technicalcore.application.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.Bucket;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.MachineSettings;
import net.ofatech.technicalcore.domain.machine.Pasted;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SideMode;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeGrid;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.signal.Run;
import net.ofatech.technicalcore.domain.signal.SignalSetting;
import net.ofatech.technicalcore.domain.signal.StockReading;
import net.ofatech.technicalcore.domain.signal.SwitchChoice;
import net.ofatech.technicalcore.domain.signal.Wiring;

/**
 * What a player can do with one block. Made when its screen opens; every call checks everything again, because the screen
 * may be older than the world. Use it on the world thread.
 *
 * @param <S> an item stack
 */
public final class MachineActions<S> {

    /**
     * @param distance how far the player is from the block now
     * @param reach the furthest distance that is allowed
     */
    public record Visitor(PlayerId player, boolean admin, double distance, double reach) {}

    /** The items of the player. */
    public interface Purse<S> {

        /**
         * @param wanted how many of which item id
         * @return the items taken, or empty if some are missing; then nothing was taken
         */
        Optional<List<S>> take(Map<String, Integer> wanted);

        /** Must not lose the item: without room it goes on the ground. */
        void give(S stack);

        /** Gives one new item, as {@link #give} does. */
        void giveNew(String item);
    }

    private final PlacedBlocks<S> blocks;
    private final BlockPos pos;
    private final Object opened;
    private SavedData discardConfirmedAgainst;

    public MachineActions(PlacedBlocks<S> blocks, BlockPos pos) {
        this.blocks = blocks;
        this.pos = pos;
        this.opened = blocks.identity(pos);
    }

    public Result<Readout> view(Visitor visitor) {
        return here(visitor)
                .flatMap(ok -> blocks.access(pos).use(visitor.player(), visitor.admin()))
                .map(ok -> blocks.readout(pos).orElseThrow());
    }

    public Result<Void> setFace(Visitor visitor, Face face, boolean open) {
        return change(visitor, () -> blocks.setFace(pos, face, open) ? Result.success() : off());
    }

    public Result<Void> setSide(Visitor visitor, Face face, String channel, SideMode mode) {
        return change(visitor, () -> blocks.setSide(pos, face, channel, mode) ? Result.success() : off());
    }

    public Result<Void> setPrivate(Visitor visitor, boolean closed) {
        return change(visitor, () -> {
            Access access = blocks.access(pos);
            if (closed && access.owner() == null) {
                return Result.failure(Error.conflict("Machine.NoOwner", "This machine has no owner"));
            }
            return blocks.setPrivate(pos, closed) ? Result.success() : off();
        });
    }

    public Result<Void> setRun(Visitor visitor, Run run) {
        return run == null ? noRun() : change(visitor, () -> blocks.setRun(pos, run) ? Result.success() : off());
    }

    public boolean isStockSensor() {
        return blocks.isStockSensor(pos);
    }

    public Result<StockReading> stockSensor(Visitor visitor) {
        return here(visitor)
                .flatMap(ok -> stockUse(visitor))
                .flatMap(ok -> blocks.stockSensor(pos)
                        .map(Result::success)
                        .orElseGet(() -> Result.failure(
                                Error.conflict("Machine.NoStockSensor", "There is no working stock sensor here"))));
    }

    public Result<Void> setStockThresholds(Visitor visitor, long low, long high) {
        return change(
                visitor,
                () -> stockUse(visitor).flatMap(ok -> {
                    if (!StockSensor.valid(low, high)) {
                        return Result.failure(Error.conflict(
                                "Machine.StockThresholds", "Use whole numbers: 0 ≤ low ≤ high ≤ 1,000,000,000"));
                    }
                    return blocks.setStockThresholds(pos, low, high) ? Result.success() : off();
                }));
    }

    private Result<Void> stockUse(Visitor visitor) {
        return blocks.mayUseStock(pos, visitor.player(), visitor.admin())
                ? Result.success()
                : Result.failure(Error.forbidden("Machine.StockNotAllowed", "You may not use this stock sensor here"));
    }

    /** Only a private block has a list, and only somebody who is online can be put on it. */
    public Result<Void> trust(Visitor visitor, PlayerId player, PlayerNames names) {
        return list(visitor, () -> {
            Access access = blocks.access(pos);
            if (player.equals(access.owner())) {
                return Result.failure(Error.conflict("Machine.IsOwner", "The owner may always use it"));
            }
            if (access.trusted().contains(player)) {
                return Result.success();
            }
            if (access.trusted().size() >= Access.TRUSTED_LIMIT) {
                return Result.failure(Error.conflict("Machine.TrustedFull", "The list is full"));
            }
            if (!names.remember(player)) {
                return Result.failure(Error.conflict("Machine.NotOnline", "That player is not online"));
            }
            return blocks.trust(pos, player, true) ? Result.success() : off();
        });
    }

    /** @return the screen of the list, for who may change it */
    public Result<List<TrustList.Row>> trustList(Visitor visitor, PlayerNames names) {
        List<TrustList.Row> rows = new ArrayList<>();
        return list(visitor, () -> {
                    rows.addAll(TrustList.rows(blocks.access(pos), names));
                    return Result.success();
                })
                .map(done -> rows);
    }

    public Result<Void> untrust(Visitor visitor, PlayerId player) {
        return list(visitor, () -> blocks.trust(pos, player, false) ? Result.success() : off());
    }

    private Result<Void> list(Visitor visitor, Supplier<Result<Void>> action) {
        return change(
                visitor,
                () -> blocks.access(pos).closed()
                        ? action.get()
                        : Result.failure(Error.conflict("Machine.NotPrivate", "Make this machine private first")));
    }

    /** Both the machine's owner and the visitor must be allowed to use the switch. */
    public Result<Void> link(Visitor visitor, BlockPos source) {
        return change(
                visitor,
                () -> blocks.link(pos, source, visitor.player())
                        ? Result.success()
                        : Result.failure(Error.conflict("Machine.NotASwitch", "No switch there that you may use")));
    }

    /** Links the machine to a ControlCore frequency, so it runs by that frequency's signal. */
    public Result<Void> linkFrequency(Visitor visitor, String frequency) {
        return change(
                visitor,
                () -> blocks.linkFrequency(pos, frequency, visitor.player())
                        ? Result.success()
                        : Result.failure(Error.conflict("Machine.NoFrequency", "No frequency you may use there")));
    }

    /** Sets what frequency this switch block sends on. The player must be able to change the switch. */
    public Result<Void> setFrequency(Visitor visitor, String frequency) {
        return change(
                visitor,
                () -> blocks.setSignalFrequency(pos, frequency, visitor.player())
                        ? Result.success()
                        : Result.failure(Error.conflict("Machine.NoFrequency", "No frequency you may use there")));
    }

    public Result<Void> unlink(Visitor visitor) {
        return change(visitor, () -> blocks.unlink(pos) ? Result.success() : off());
    }

    /** For who may change the block, because what is copied includes the place of its switch. */
    public Result<MachineSettings> copy(Visitor visitor) {
        return allowed(visitor).flatMap(ok -> {
            Readout read = blocks.readout(pos).orElseThrow();
            Optional<Wiring> wiring = blocks.wiring(pos);
            if (!read.facesChange() && wiring.isEmpty()) {
                return noSettings();
            }
            SignalSetting signal = wiring.isEmpty() ? null : signalSetting().value();
            return Result.success(new MachineSettings(
                    blocks.address(pos),
                    read.facesChange() ? read.closed() : null,
                    read.sides(),
                    signal == null ? null : signal.run(),
                    signal == null ? null : signal.switchAt(),
                    signal == null ? null : signal.frequency()));
        });
    }

    /** Takes what fits this block, and says what was left. */
    public Result<Pasted> paste(Visitor visitor, MachineSettings settings) {
        return allowed(visitor).flatMap(ok -> {
            if (settings == null) {
                return Result.failure(Error.conflict("Machine.NothingCopied", "Copy a block first"));
            }
            Readout before = blocks.readout(pos).orElseThrow();
            Optional<Wiring> wiring = blocks.wiring(pos);
            if (!before.facesChange() && wiring.isEmpty()) {
                return noSettings();
            }
            if (settings.closed() != null) {
                for (Face face : Face.values()) {
                    boolean open = !settings.closed().contains(face);
                    // Only where it differs, because this also clears what was set on the face by channel.
                    if (open == before.closed().contains(face)) {
                        blocks.setFace(pos, face, open);
                    }
                }
            }
            boolean sidesLeft = pasteSides(settings.sides());
            boolean runLeft = settings.run() != null && wiring.isEmpty();
            boolean switchLeft =
                    (settings.switchAt() != null || settings.switchFrequency() != null) && wiring.isEmpty();
            if (settings.run() != null && wiring.isPresent()) {
                blocks.setRun(pos, settings.run());
                if (settings.switchFrequency() != null) {
                    BlockAddress here = blocks.address(pos);
                    switchLeft = !here.world().equals(settings.from().world())
                            || !here.grid().equals(settings.from().grid())
                            || !blocks.linkFrequency(pos, settings.switchFrequency(), visitor.player());
                } else if (settings.switchAt() == null) {
                    blocks.unlink(pos);
                } else {
                    BlockAddress here = blocks.address(pos);
                    switchLeft = !here.world().equals(settings.from().world())
                            || !here.grid().equals(settings.from().grid())
                            || !blocks.link(pos, settings.switchAt(), visitor.player());
                }
            }
            return Result.success(new Pasted(sidesLeft, runLeft, switchLeft));
        });
    }

    /** @return whether a channel was left, because this block has no such one or it only turns on and off */
    private boolean pasteSides(List<Readout.Channel> sides) {
        List<Readout.Channel> here = blocks.readout(pos).orElseThrow().sides();
        boolean left = false;
        for (Readout.Channel wanted : sides) {
            Readout.Channel found = here.stream()
                    .filter(channel -> channel.id().equals(wanted.id()))
                    .findFirst()
                    .orElse(null);
            if (found == null
                    || (found.oneWay()
                            && wanted.faces().values().stream()
                                    .anyMatch(mode -> mode == SideMode.IN || mode == SideMode.OUT))) {
                left = true;
                continue;
            }
            wanted.faces().forEach((face, mode) -> {
                if (found.faces().get(face) != mode) {
                    blocks.setSide(pos, face, wanted.id(), mode);
                }
            });
        }
        return left;
    }

    /** @return whether the face is open now */
    public Result<Boolean> toggleFace(Visitor visitor, Face face) {
        return allowed(visitor).flatMap(ok -> {
            boolean open = blocks.readout(pos).orElseThrow().closed().contains(face);
            return blocks.setFace(pos, face, open) ? Result.success(open) : noSettings();
        });
    }

    private static <T> Result<T> noSettings() {
        return Result.failure(Error.conflict("Machine.NoSettings", "This block has no sides or settings to change"));
    }

    public Result<Optional<Wiring>> wiring(Visitor visitor) {
        return view(visitor).map(ok -> blocks.wiring(pos));
    }

    /** The switches this player may choose, for one who may change the machine. {@link #link} checks again. */
    public Result<List<SwitchChoice>> switches(Visitor visitor) {
        return here(visitor)
                .flatMap(ok -> blocks.access(pos).change(visitor.player(), visitor.admin()))
                .flatMap(ok -> blocks.access(pos).owner() == null
                        ? Result.failure(Error.conflict("Machine.NoOwner", "This machine has no owner"))
                        : Result.success(blocks.switches(pos, visitor.player())));
    }

    /** The frequencies this player may choose as a wireless switch. {@link #linkFrequency} checks again. */
    public Result<List<SwitchChoice>> frequencySwitches(Visitor visitor) {
        return here(visitor)
                .flatMap(ok -> blocks.access(pos).change(visitor.player(), visitor.admin()))
                .flatMap(ok -> {
                    PlayerId owner = blocks.access(pos).owner();
                    return owner == null && blocks.wiring(pos).isPresent()
                            ? Result.failure(Error.conflict("Machine.NoOwner", "This machine has no owner"))
                            : Result.success(blocks.frequencyChoices(owner, visitor.player()));
                });
    }

    public Result<String> sendingFrequency(Visitor visitor) {
        return view(visitor).map(readout -> blocks.sendingFrequency(pos));
    }

    /**
     * The {@code own} calls are for a mod acting for itself: no player and no right to change the machine is asked. A
     * switch must still be a signal block in reach that the machine's owner may use.
     */
    public Result<Void> ownSetRun(Run run) {
        if (run == null) {
            return noRun();
        }
        return blocks.setRun(pos, run) ? Result.success() : off();
    }

    private static Result<Void> noRun() {
        return Result.failure(Error.validation("Machine.NoRun", "Say when the machine runs"));
    }

    public Result<Void> ownLink(BlockPos source) {
        return ownedMachine()
                .flatMap(owner -> blocks.link(pos, source, owner)
                        ? Result.success()
                        : Result.failure(Error.conflict("Machine.NotASwitch", "No switch there that you may use")));
    }

    public Result<Void> ownLinkFrequency(String frequency) {
        return ownedMachine()
                .flatMap(owner -> blocks.ownLinkFrequency(pos, frequency)
                        ? Result.success()
                        : Result.failure(Error.conflict("Machine.NoFrequency", "No frequency you may use there")));
    }

    public Result<Void> ownUnlink() {
        return blocks.unlink(pos) ? Result.success() : off();
    }

    public Result<List<SwitchChoice>> ownSwitches() {
        return ownedMachine().map(owner -> blocks.switches(pos, owner));
    }

    public Result<List<SwitchChoice>> ownFrequencySwitches() {
        if (!blocks.wiring(pos).isPresent()
                && blocks.readout(pos)
                        .filter(read -> read.kind() == BlockKind.SIGNAL)
                        .isPresent()) {
            return Result.success(blocks.frequencyChoices(blocks.access(pos).owner(), null));
        }
        return ownedMachine().map(owner -> blocks.frequencyChoices(owner, null));
    }

    public Result<Void> ownSetFrequency(String frequency) {
        return blocks.setSignalFrequency(pos, frequency, null)
                ? Result.success()
                : Result.failure(Error.conflict("Machine.NoFrequency", "No frequency you may use there"));
    }

    /** Reads for a mod: it checks nothing about who asks. */
    public Result<SignalSetting> signalSetting() {
        return blocks.wiring(pos)
                .map(wiring -> {
                    BlockPos offset = wiring.source();
                    BlockPos at = offset == null
                            ? null
                            : new BlockPos(pos.x() + offset.x(), pos.y() + offset.y(), pos.z() + offset.z());
                    return Result.success(new SignalSetting(wiring.run(), at, wiring.frequency()));
                })
                .orElseGet(() -> Result.failure(Error.notFound("Machine.Gone", "This machine is no longer there")));
    }

    private Result<PlayerId> ownedMachine() {
        if (blocks.wiring(pos).isEmpty()) {
            return Result.failure(Error.notFound("Machine.Gone", "This machine is no longer there"));
        }
        PlayerId owner = blocks.access(pos).owner();
        return owner == null
                ? Result.failure(Error.conflict("Machine.NoOwner", "This machine has no owner"))
                : Result.success(owner);
    }

    public Result<Void> setMode(Visitor visitor, Readout.Mode mode) {
        return change(
                visitor,
                () -> blocks.setMode(pos, mode)
                        ? Result.success()
                        : Result.failure(Error.conflict("Machine.NoMode", "This block cannot be switched")));
    }

    /** Turns a hand crank. Everyone who may use the block can do it. */
    public Result<Void> press(Visitor visitor) {
        return view(visitor)
                .flatMap(ok -> blocks.press(pos)
                        ? Result.success()
                        : Result.failure(Error.conflict("Machine.NoCrank", "This block is not turned by hand")));
    }

    /** Closes an open fuse. Everyone who may use the block can do it. */
    public Result<Void> resetFuse(Visitor visitor) {
        return view(visitor)
                .flatMap(ok -> blocks.resetFuse(pos)
                        ? Result.success()
                        : Result.failure(Error.conflict("Machine.NoOpenFuse", "This is not an open fuse")));
    }

    /**
     * @param mayUse whether the player may use the block beside this face; asked only if the pipe would pull from it or
     *     push into it
     */
    public Result<Void> setPipeFace(Visitor visitor, Face face, PipeFace setting, Predicate<Face> mayUse) {
        return change(visitor, () -> {
            if (blocks.readout(pos).orElseThrow().kind() != BlockKind.PIPE) {
                return Result.failure(Error.conflict("Machine.NoPipe", "This block is not a pipe"));
            }
            boolean touches = setting.mode() == FaceMode.PULL || setting.mode() == FaceMode.PUSH;
            if (touches && !(blocks.mayTouch(pos, face, setting.mode()) && mayUse.test(face))) {
                return Result.failure(
                        Error.forbidden("Machine.NotAllowedThere", "You may not use the block beside this face"));
            }
            return blocks.setPipeFace(pos, face, setting) ? Result.success() : off();
        });
    }

    /** Why the set of this pulling face waits, or {@link PipeGrid.Waiting#NONE}. */
    public PipeGrid.Waiting pipeWaiting(Face face) {
        return blocks.pipeWaitingAt(pos, face);
    }

    /** Pours one full bucket the player carries into a tank. */
    public Result<Void> emptyBucket(Visitor visitor, List<Bucket> buckets, Purse<S> purse) {
        return change(visitor, () -> blocks.emptyBucket(pos, buckets, purse));
    }

    /** Fills one empty bucket the player carries from a tank. */
    public Result<Void> fillBucket(Visitor visitor, List<Bucket> buckets, Purse<S> purse) {
        return change(visitor, () -> blocks.fillBucket(pos, buckets, purse));
    }

    public Result<Void> prepareBigTankDiscard(Visitor visitor, Predicate<String> known) {
        discardConfirmedAgainst = bigTankDiscardCandidate(visitor, known).orElse(null);
        return discardConfirmedAgainst != null ? Result.success() : cannotDiscardBigTank();
    }

    public void cancelBigTankDiscard() {
        discardConfirmedAgainst = null;
    }

    public boolean bigTankDiscardPending(Visitor visitor, Predicate<String> known) {
        return discardConfirmedAgainst != null
                && bigTankDiscardCandidate(visitor, known)
                        .filter(discardConfirmedAgainst::equals)
                        .isPresent();
    }

    public boolean canDiscardBigTank(Visitor visitor, Predicate<String> known) {
        return bigTankDiscardCandidate(visitor, known).isPresent();
    }

    public Result<Void> confirmBigTankDiscard(Visitor visitor, Predicate<String> known, Predicate<String> history) {
        boolean confirmed = bigTankDiscardPending(visitor, known);
        cancelBigTankDiscard();
        return confirmed ? blocks.discardBigTank(pos, history) : cannotDiscardBigTank();
    }

    private Optional<SavedData> bigTankDiscardCandidate(Visitor visitor, Predicate<String> known) {
        return visitor.admin() && here(visitor).isSuccess()
                ? blocks.bigTankDiscardCandidate(pos, known)
                : Optional.empty();
    }

    private static Result<Void> cannotDiscardBigTank() {
        return Result.failure(Error.forbidden(
                "Machine.BigTankDiscardRefused", "Only an admin can confirm discarding invalid big tank data"));
    }

    /** @param item id of an upgrade item the player carries */
    public Result<Void> addUpgrade(Visitor visitor, String item, Purse<S> purse) {
        return change(visitor, () -> blocks.addUpgrade(pos, item, purse));
    }

    /** @param index which upgrade, from 0 */
    public Result<Void> removeUpgrade(Visitor visitor, int index, Purse<S> purse) {
        return change(visitor, () -> blocks.removeUpgrade(pos, index, purse));
    }

    /** @param from the tier the player saw, so a second click does not buy one more */
    public Result<Void> raiseTier(Visitor visitor, int from, Purse<S> purse) {
        return change(visitor, () -> blocks.raiseTier(pos, from, purse));
    }

    static Result<Void> off() {
        return Result.failure(Error.unavailable("Machine.Off", "This machine is off and cannot be changed"));
    }

    private Result<Void> change(Visitor visitor, Supplier<Result<Void>> action) {
        return allowed(visitor).flatMap(ok -> action.get());
    }

    private Result<Void> allowed(Visitor visitor) {
        return here(visitor).flatMap(ok -> blocks.access(pos).change(visitor.player(), visitor.admin()));
    }

    private Result<Void> here(Visitor visitor) {
        return Access.click(opened, blocks.identity(pos), visitor.distance(), visitor.reach());
    }
}
