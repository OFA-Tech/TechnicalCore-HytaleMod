package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.modules.blockanimation.BlockAnimationModule;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.line.Line;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.rotation.LineSpeed;
import net.ofatech.technicalcore.domain.rotation.ShaftLines;

/**
 * Makes the turning blocks of one grid play their animation as fast as their line turns. Nothing else depends on it, so
 * if it fails the blocks stand still and the machines go on.
 */
final class ShaftVisuals {

    /** Shows how one block turns. */
    interface Display {

        /** @param speed as in {@link ShaftLines#speedOf} */
        void show(BlockPos pos, long speed);
    }

    private record Seen(LineSpeed speed, boolean paused) {}

    /** Every change is sent to the players and marks the area for saving. */
    static final int MAX_PER_TICK = 200;

    /** Block state of a block that turns the other way, because Hytale cannot play an animation backwards. */
    static final String BACKWARDS = "Backwards";

    private static final String FORWARDS = "default";

    /** Our animations make one turn in one second. */
    private static final float NORMAL_SPEED = 60f * LineSpeed.ONE_RPM;

    private final Display display;
    private final Log log;
    private final Set<BlockPos> waiting = new LinkedHashSet<>();
    private Map<Line, Seen> seen = new IdentityHashMap<>();
    private boolean off;

    ShaftVisuals(Display display, Log log) {
        this.display = display;
        this.log = log;
    }

    static ShaftVisuals of(ChunkGrid grid, Log log) {
        return new ShaftVisuals((pos, speed) -> show(grid, pos, speed), log);
    }

    /** Call it after each step, on the world thread and outside of Hytale's own work on its blocks. */
    void tick(ShaftLines lines) {
        if (off) {
            return;
        }
        try {
            findChanges(lines);
            showWaiting(lines);
        } catch (RuntimeException | LinkageError e) {
            off = true;
            log.error("Turning blocks are no longer animated until the world is loaded again", e);
        }
    }

    private void findChanges(ShaftLines lines) {
        Map<Line, Seen> current = new IdentityHashMap<>();
        for (Line line : lines.all()) {
            LineSpeed speed = lines.speed(line);
            if (speed == null) {
                continue;
            }
            boolean paused = lines.pausedBy(line) != null;
            Seen before = seen.get(line);
            // The same object, not an equal one: a line that grew can turn exactly as before.
            if (before == null || before.speed != speed || before.paused != paused) {
                waiting.addAll(line.members());
            }
            current.put(line, new Seen(speed, paused));
        }
        seen = current;
    }

    private void showWaiting(ShaftLines lines) {
        Iterator<BlockPos> next = waiting.iterator();
        for (int i = 0; i < MAX_PER_TICK && next.hasNext(); i++) {
            BlockPos pos = next.next();
            next.remove();
            if (lines.lineAt(pos) != null) {
                display.show(pos, lines.speedOf(pos));
            }
        }
    }

    static float animationSpeed(long speed) {
        return Math.abs(speed) / NORMAL_SPEED;
    }

    /** @param facing where the top of the block points */
    static boolean isBackwards(long speed, Face facing) {
        return speed * facing.sign() < 0;
    }

    private static void show(ChunkGrid grid, BlockPos pos, long speed) {
        Ref<ChunkStore> section = grid.getChunkSectionReferenceAtBlock(pos.x(), pos.y(), pos.z());
        if (section == null || !section.isValid()) {
            return;
        }
        BlockSection blocks = grid.getStore().getComponent(section, BlockSection.getComponentType());
        BlockType type =
                blocks == null ? null : BlockType.getAssetMap().getAsset(blocks.get(pos.x(), pos.y(), pos.z()));
        // A gearbox turns on all sides at once, so it has no animation.
        if (type == null || type.getBlockForState(BACKWARDS) == null) {
            return;
        }
        if (speed != 0) {
            Face facing = BlockSystems.facing(blocks.getRotation(pos.x(), pos.y(), pos.z()));
            boolean backwards = isBackwards(speed, facing);
            if (backwards != BACKWARDS.equals(type.getStateForBlock(type))) {
                BlockOperations.setBlockInteractionState(
                        grid, section, pos.x(), pos.y(), pos.z(), type, backwards ? BACKWARDS : FORWARDS, false);
            }
        }
        BlockAnimationModule.get().setBlockAnimationSpeed(grid, pos.x(), pos.y(), pos.z(), animationSpeed(speed));
    }
}
