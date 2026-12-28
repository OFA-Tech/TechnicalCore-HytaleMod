package net.ofatech.technicalcore.api;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.MachineSettings;
import net.ofatech.technicalcore.domain.machine.Pasted;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.signal.Run;
import net.ofatech.technicalcore.domain.signal.Signal;
import net.ofatech.technicalcore.domain.signal.SignalSetting;
import net.ofatech.technicalcore.domain.signal.StockReading;
import net.ofatech.technicalcore.domain.signal.SwitchChoice;
import net.ofatech.technicalcore.domain.structure.Check;
import net.ofatech.technicalcore.domain.structure.Shape;

/**
 * The placed machines, generators, batteries, cables, pipes, tanks and turning blocks. Only loaded blocks of a world itself are found, not blocks on
 * something that moves.
 *
 * <p>Call it from any thread, and never wait for an answer on a world's thread: that world gives the answer. What you
 * chain to the answer may run on the world's thread. A world that does not answer in time gives
 * {@code Machine.NoAnswer}; the change may then still happen later.
 *
 * <p>Every change acts for a player and is checked like a click on the block's screen: the player is in that world and
 * in reach, is the owner or an admin unless the call says otherwise, and pays with the items they carry.
 */
public interface BlocksApi {

    /** Reads a block for your mod, also a private one. Ask yourself whether the player you show it to may see it. */
    CompletableFuture<Result<Readout>> read(BlockAddress at);

    /**
     * Looks at what stands around a block, as a machine of that shape there would. It takes no place, saves nothing and
     * changes nothing. The block's rotation says where its front points.
     *
     * @param owner who must be allowed to build at every place, or null for land nobody claimed
     * @return which places are wrong or could not be read
     */
    CompletableFuture<Result<Check>> checkShape(BlockAddress main, PlayerId owner, Shape shape);

    /** @param open whether cables connect to this face */
    CompletableFuture<Result<Void>> setFace(PlayerId player, BlockAddress at, Face face, boolean open);

    /**
     * @param closed whether only the owner, trusted players and admins may use it. Only the owner and admins may break
     *     or change it.
     */
    CompletableFuture<Result<Void>> setPrivate(PlayerId player, BlockAddress at, boolean closed);

    /**
     * Lets another player use a private block, up to 16 of them, as its owner or an admin. Only somebody online can be
     * added. {@link #read} shows the list in its access.
     */
    CompletableFuture<Result<Void>> trust(PlayerId player, BlockAddress at, PlayerId other);

    CompletableFuture<Result<Void>> untrust(PlayerId player, BlockAddress at, PlayerId other);

    /**
     * What a signal block says now, from any thread. It checks no claim and no private setting: it is for mods, not
     * for players. A place with no signal block of ours answers {@link Signal#UNKNOWN}.
     */
    CompletableFuture<Result<Signal>> signal(BlockAddress at);

    /** When a machine runs and by which switch. Like {@link #read}, it checks nothing about who asks. */
    CompletableFuture<Result<SignalSetting>> signalSetting(BlockAddress at);

    /** Reads a stock sensor as on its screen, without changing its signal or moving stock. */
    CompletableFuture<Result<StockReading>> stockSensor(PlayerId player, BlockAddress at);

    /** Sets both thresholds as on the screen. The player must be allowed to change the sensor. */
    CompletableFuture<Result<Void>> setStockThresholds(PlayerId player, BlockAddress at, long low, long high);

    /** The switches the player could choose for this machine, nearest first, as the machine's screen lists them. */
    CompletableFuture<Result<List<SwitchChoice>>> switches(PlayerId player, BlockAddress at);

    /** The switches your mod could set: those the machine's owner may use. */
    CompletableFuture<Result<List<SwitchChoice>>> switches(BlockAddress at);

    CompletableFuture<Result<Void>> setRun(PlayerId player, BlockAddress at, Run run);

    /** Sets when a machine runs, for your mod itself. No right to change the machine is asked. */
    CompletableFuture<Result<Void>> setRun(BlockAddress at, Run run);

    /** @param switchAt one of {@link #switches(PlayerId, BlockAddress)}, or null for no switch */
    CompletableFuture<Result<Void>> setSwitch(PlayerId player, BlockAddress at, BlockPos switchAt);

    /**
     * Sets the switch for your mod itself. It must still be a signal block in reach that the machine's owner may use.
     *
     * @param switchAt the place of the switch, or null for no switch
     */
    CompletableFuture<Result<Void>> setSwitch(BlockAddress at, BlockPos switchAt);

    /**
     * Sets the switch for your mod itself to a ControlCore frequency. The machine's owner must be able to listen to
     * the frequency.
     *
     * @param frequency the frequency's id, or null for no switch
     */
    CompletableFuture<Result<Void>> linkFrequency(BlockAddress at, String frequency);

    /** @param frequency a frequency id from {@link #frequencySwitches(PlayerId, BlockAddress)}, or null for no switch */
    CompletableFuture<Result<Void>> linkFrequency(PlayerId player, BlockAddress at, String frequency);

    /** The frequencies the player could choose for this machine or sender. */
    CompletableFuture<Result<List<SwitchChoice>>> frequencySwitches(PlayerId player, BlockAddress at);

    /** The frequencies the owner of this machine or sender may use. This variant may return private names. */
    CompletableFuture<Result<List<SwitchChoice>>> frequencySwitches(BlockAddress at);

    /**
     * Sets what frequency a signal block sends on. The player must be able to change the block, and both the player
     * and the block's owner must be allowed to use the frequency. Use null or empty to stop sending.
     */
    CompletableFuture<Result<Void>> setSwitchFrequency(PlayerId player, BlockAddress at, String frequency);

    /** Sets what frequency a switch block sends on, for your mod itself. The switch's owner must be able to use it. */
    CompletableFuture<Result<Void>> setSwitchFrequency(BlockAddress at, String frequency);

    /**
     * What the wrench copies: closed faces, sides, run setting and switch. Never the owner, the private setting, the
     * trusted list or upgrades.
     */
    CompletableFuture<Result<MachineSettings>> copySettings(PlayerId player, BlockAddress at);

    /** Gives a block the copied settings, as far as they fit it. The answer says what was left. */
    CompletableFuture<Result<Pasted>> pasteSettings(PlayerId player, BlockAddress at, MachineSettings settings);

    /** Switches a converter. */
    CompletableFuture<Result<Void>> setMode(PlayerId player, BlockAddress at, Readout.Mode mode);

    /** Turns a hand crank for a while. Everyone who may use the block can do it. */
    CompletableFuture<Result<Void>> press(PlayerId player, BlockAddress at);

    /** Closes an open fuse. Everyone who may use the block can do it. */
    CompletableFuture<Result<Void>> resetFuse(PlayerId player, BlockAddress at);

    /**
     * Sets what one face of a pipe does. To pull or push, the player must also be allowed to use the block beside it.
     */
    CompletableFuture<Result<Void>> setPipeFace(PlayerId player, BlockAddress at, Face face, PipeFace setting);

    /** Pours one full bucket the player carries into a tank, all of it or nothing. */
    CompletableFuture<Result<Void>> emptyBucket(PlayerId player, BlockAddress at);

    /** Fills one empty bucket the player carries from a tank. */
    CompletableFuture<Result<Void>> fillBucket(PlayerId player, BlockAddress at);

    /** @param item id of an upgrade item the player carries */
    CompletableFuture<Result<Void>> addUpgrade(PlayerId player, BlockAddress at, String item);

    /** @param index which upgrade of {@link Readout#upgrades()}, from 0 */
    CompletableFuture<Result<Void>> removeUpgrade(PlayerId player, BlockAddress at, int index);

    /** @param from the tier it has now, so that asking twice does not buy two tiers */
    CompletableFuture<Result<Void>> raiseTier(PlayerId player, BlockAddress at, int from);
}
