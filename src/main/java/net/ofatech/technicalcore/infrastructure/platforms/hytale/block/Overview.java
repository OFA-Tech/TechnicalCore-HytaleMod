package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.component.ResourceType;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.Problem;
import net.ofatech.technicalcore.domain.ports.system.Log;

/** Asks every world about our blocks. Each world answers on its own thread, so nothing here waits. */
record Overview(ResourceType<ChunkStore, WorldBlocks> worldBlocks, Log log) {

    private static final int ANSWER_SECONDS = 5;

    record Entry(BlockAddress at, Problem problem) {}

    /** @return what an admin should look at; a world that does not answer is left out and logged */
    CompletableFuture<List<Entry>> problems() {
        List<CompletableFuture<List<Entry>>> answers = new ArrayList<>();
        for (World world : Universe.get().getWorlds().values()) {
            answers.add(ask(
                    world,
                    List.of(),
                    blocks -> blocks.problems().stream()
                            .map(problem -> new Entry(new BlockAddress(world.getName(), problem.pos()), problem))
                            .toList()));
        }
        return CompletableFuture.allOf(answers.toArray(CompletableFuture[]::new))
                .thenApply(done -> answers.stream()
                        .flatMap(answer -> answer.join().stream())
                        .toList());
    }

    /** @return whether something was stopped there */
    CompletableFuture<Boolean> resume(BlockAddress at) {
        World world = Universe.get().getWorld(at.world());
        return world == null
                ? CompletableFuture.completedFuture(false)
                : ask(world, false, blocks -> blocks.resume(at.pos()));
    }

    /** @param otherwise the answer if the world gives none */
    <T> CompletableFuture<T> ask(World world, T otherwise, Function<WorldBlocks, T> question) {
        try {
            return CompletableFuture.supplyAsync(
                            () -> question.apply(
                                    world.getChunkStore().getStore().getResource(worldBlocks)),
                            world)
                    .orTimeout(ANSWER_SECONDS, TimeUnit.SECONDS)
                    .exceptionally(error -> noAnswer(world, error, otherwise));
        } catch (RuntimeException e) {
            // A world that is stopping refuses the question right away.
            return CompletableFuture.completedFuture(noAnswer(world, e, otherwise));
        }
    }

    private <T> T noAnswer(World world, Throwable error, T otherwise) {
        log.error("World " + world.getName() + " did not answer about its machines", error);
        return otherwise;
    }
}
