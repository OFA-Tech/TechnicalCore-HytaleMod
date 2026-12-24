package net.ofatech.technicalcore.probe;

import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.system.tick.TickingSystem;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.energy.EnergyLines;
import net.ofatech.technicalcore.domain.energy.LineFlow;
import net.ofatech.technicalcore.domain.energy.LineLoad;
import net.ofatech.technicalcore.domain.energy.Step;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.line.Line;

/**
 * Check 10: the real line code with 1,000 cables and 100 machines each tick, and a write to every probe block in the
 * world once per 20 ticks. The 100 machines are numbers, not blocks.
 */
final class ProbeCost extends TickingSystem<ChunkStore> {

    static volatile boolean running;

    private static final int CABLES = 1000;
    private static final int REPORT_TICKS = 200;

    private final EnergyLines lines = new EnergyLines();
    private final EnergyLines.Ports ports = new EnergyLines.Ports() {
        private final LineLoad load =
                new LineLoad(Collections.nCopies(90, 5L), Collections.nCopies(10, 45L), List.of());

        @Override
        public LineLoad load(Line line) {
            return load;
        }

        @Override
        public void apply(Line line, LineFlow flow) {}
    };

    private int ticks;
    private int blocks;
    private long sum;
    private long worst;

    ProbeCost() {
        for (int i = 0; i < CABLES; i++) {
            lines.add(new BlockPos(i % 32, 0, i / 32), new Cable(1000, 100_000), EnumSet.allOf(Face.class), 500);
        }
    }

    @Override
    public void tick(float dt, int systemIndex, @Nonnull Store<ChunkStore> store) {
        if (!running) {
            return;
        }
        long start = System.nanoTime();
        lines.step(Step.first(50), ports);
        if (ticks % 20 == 0) {
            blocks = 0;
            store.forEachChunk(ProbeBlock.type, (chunk, buffer) -> {
                for (int i = 0; i < chunk.size(); i++) {
                    chunk.getComponent(i, ProbeBlock.type).energy++;
                    chunk.getComponent(i, BlockModule.BlockStateInfo.getComponentType())
                            .markNeedsSaving(buffer);
                    blocks++;
                }
            });
        }
        long took = System.nanoTime() - start;
        sum += took;
        worst = Math.max(worst, took);
        if (++ticks == REPORT_TICKS) {
            HytaleLogger.getLogger()
                    .at(Level.INFO)
                    .log("tcprobe cost: average %s us, worst %s us, %s probe blocks", sum / ticks / 1000, worst / 1000, blocks);
            ticks = 0;
            sum = 0;
            worst = 0;
        }
    }
}
