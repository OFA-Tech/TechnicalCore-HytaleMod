package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.ofatech.technicalcore.application.machine.MachineActions.Visitor;
import net.ofatech.technicalcore.application.machine.PlacedBlocks;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.structure.Check;
import net.ofatech.technicalcore.domain.structure.Shape;

/** The running server, as {@link BlockCalls} sees it. */
record HytaleWorlds(Supplier<Overview> worlds, HytaleItems items, Predicate<PlayerId> admins, Log log)
        implements BlockCalls.Worlds {

    private static final AtomicBoolean CLAIMS_FAILED = new AtomicBoolean();

    @Override
    public <T> CompletableFuture<Result<T>> ask(BlockAddress at, Function<BlockCalls.Spot, Result<T>> question) {
        World world = Universe.get().getWorld(at.world());
        // Reach is measured in the world, so a block on something that moves cannot be checked yet.
        if (world == null || !at.grid().isEmpty()) {
            return CompletableFuture.completedFuture(Result.failure(BlockCalls.gone()));
        }
        Result<T> noAnswer = Result.failure(Error.unavailable("Machine.NoAnswer", "The world did not answer in time"));
        // The world's own chunk store is its main grid.
        return worlds.get()
                .ask(
                        world,
                        noAnswer,
                        blocks -> question.apply(
                                spot(world, blocks.grid(world.getChunkStore()).blocks())));
    }

    private BlockCalls.Spot spot(World world, PlacedBlocks<ItemStack> blocks) {
        return new BlockCalls.Spot() {
            @Override
            public PlacedBlocks<ItemStack> blocks() {
                return blocks;
            }

            @Override
            public BlockCalls.Caller caller(PlayerId id, BlockPos at) {
                return HytaleWorlds.this.caller(world, id, at);
            }

            @Override
            public Check check(BlockPos main, PlayerId owner, Shape shape) {
                var grid = world.getChunkStore();
                var section = BlockContainer.section(grid, main);
                if (section == null) {
                    return new Check(Check.State.CANNOT_TELL, Set.of(), List.of(), List.of(main));
                }
                return blocks.check(
                        shape,
                        main,
                        BlockSystems.facing(section.getRotation(main.x(), main.y(), main.z())),
                        owner,
                        new HytaleGround(grid, () -> 0, log, CLAIMS_FAILED));
            }
        };
    }

    private BlockCalls.Caller caller(World world, PlayerId id, BlockPos at) {
        PlayerRef player = Universe.get().getPlayer(id.value());
        Ref<EntityStore> ref = player == null ? null : player.getReference();
        Store<EntityStore> store = world.getEntityStore().getStore();
        // A player in another world belongs to another thread, so nothing of theirs is read here.
        if (ref == null || ref.getStore() != store) {
            return null;
        }
        Visitor visitor = MachinePage.visitor(player, ref, store, at, admins);
        HytalePurse purse = new HytalePurse(store, ref, items);
        return new BlockCalls.Caller() {
            @Override
            public Visitor visitor() {
                return visitor;
            }

            @Override
            public BagPurse<ItemStack> purse() {
                return purse;
            }

            @Override
            public boolean mayUse(BlockPos pos) {
                return UseQuestion.mayUse(world.getChunkStore(), pos, ref, store);
            }
        };
    }
}
