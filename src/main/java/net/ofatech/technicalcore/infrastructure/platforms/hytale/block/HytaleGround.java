package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.signal.Signal;
import net.ofatech.technicalcore.domain.structure.Ground;
import net.ofatech.technicalcore.domain.structure.Site;

/**
 * Reads the places of a structure. Call it on the world's thread.
 *
 * <p>shortcut: claims are kept for places in the world, so on a grid that moves a structure stays "can't tell". Settle
 * it with the moving-block engine.
 */
final class HytaleGround implements Ground {

    private final ChunkGrid grid;

    private final LongSupplier claimChanges;
    private final Log log;
    private final AtomicBoolean failed;

    /** @param failed shared by readers that are made anew for each question, so they log once together */
    HytaleGround(ChunkGrid grid, LongSupplier claimChanges, Log log, AtomicBoolean failed) {
        this.failed = failed;
        this.grid = grid;
        this.claimChanges = claimChanges;
        this.log = log;
    }

    @Override
    public Site.Cell cell(BlockPos at) {
        return HytaleBlockChanger.cell(grid, at);
    }

    /** The place holds a signal block without a rule, which is on while its state is On. */
    @Override
    public Signal signal(BlockPos at) {
        var section = BlockContainer.section(grid, at);
        BlockType type = section == null ? null : BlockType.getAssetMap().getAsset(section.get(at.x(), at.y(), at.z()));
        if (type == null) {
            return Signal.UNKNOWN;
        }
        return "On".equals(type.getStateForBlock(type)) ? Signal.ON : Signal.OFF;
    }

    @Override
    public long changes(BlockPos at) {
        var section = BlockContainer.section(grid, at);
        return section == null ? 0 : section.getLocalChangeCounter();
    }

    @Override
    public long claimChanges() {
        return claimChanges.getAsLong();
    }

    @Override
    public boolean claimsReadable() {
        try {
            return ControlCoreApi.get().claims().problem().isEmpty();
        } catch (RuntimeException | LinkageError e) {
            // Not reset on success here: a claim question that works resets it.
            if (failed.compareAndSet(false, true)) {
                log.warn("The claims cannot be asked, so what needs them waits: " + e);
            }
            return false;
        }
    }

    @Override
    public Site.Land land(PlayerId owner, BlockPos at) {
        if (!grid.isMainChunkGrid()) {
            return Site.Land.UNKNOWN;
        }
        return ask(
                at,
                () -> HytaleBlockChanger.land(
                        ControlCoreApi.get().claims(), owner, grid.getWorld().getName(), at.x(), at.z()));
    }

    @Override
    public Site.Land use(PlayerId player, BlockPos at) {
        if (!grid.isMainChunkGrid()) {
            return Site.Land.UNKNOWN;
        }
        return ask(
                at,
                () -> HytaleBlockChanger.use(
                        ControlCoreApi.get().claims(), player, grid.getWorld().getName(), at.x(), at.z()));
    }

    /** A question that fails answers "can't tell", and is logged once until one works again. */
    Site.Land ask(BlockPos at, Supplier<Site.Land> question) {
        try {
            Site.Land land = question.get();
            failed.set(false);
            return land;
        } catch (RuntimeException | LinkageError e) {
            if (failed.compareAndSet(false, true)) {
                log.warn("The claim at " + at + " cannot be asked, so what needs it there waits: " + e);
            }
            return Site.Land.UNKNOWN;
        }
    }
}
