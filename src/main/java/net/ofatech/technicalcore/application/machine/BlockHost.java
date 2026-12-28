package net.ofatech.technicalcore.application.machine;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.Recipe;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.Slots;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.Container;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.structure.Ground;

/**
 * What the game gives one of our blocks.
 *
 * @param <S> an item stack
 */
public interface BlockHost<S> {

    /**
     * What is beside a pipe.
     *
     * @param container its items, or null if it is ours and holds none
     * @param pos where the block is, which is not the next cell if it is larger than one
     */
    record Neighbour(Container container, BlockPos pos, boolean ours) {}

    /** A chest count is only called after the owner is allowed to use it; a null position means not loaded. */
    record StockNeighbour(BlockPos pos, boolean tank, LongSupplier items) {}

    /** A chest or tank on this face, null if it is known that there is none. */
    default StockNeighbour stock(Face face) {
        return null;
    }

    /** Shows the signal of a stock sensor or an open fuse, without changing its saved settings or block entity. */
    default void look(boolean on) {}

    /** A dropped item near the block. */
    interface Lying {
        BlockPos at();

        /** Moves what fits into the block's slots and leaves the rest lying. False if it took nothing. */
        boolean take();
    }

    /** The dropped items within this many blocks that can be picked up now. */
    default List<Lying> lying(int range) {
        return List.of();
    }

    /** The chests within this many blocks that may receive items, nearest first and in a stable order. */
    default List<Neighbour> chests(int range) {
        return List.of();
    }

    /** The plain chest at this position, or null if it is unloaded, unrolled, ours or not a chest. */
    default Neighbour chestAt(BlockPos at) {
        return null;
    }

    /** Puts the data into the block, so the game saves it together with the items in its slots. */
    void save(SavedData data);

    /** Keeps the raw data independently of the world block before an admin replaces an unreadable tank save. */
    default void keepUnreadableBigTankSave() throws IOException {
        throw new IOException("This host cannot keep a copy");
    }

    /** Only asked of a machine. */
    Slots<S> slots();

    /** @return what a machine of many blocks can read around it, or null if nothing */
    default Ground ground() {
        return null;
    }

    /**
     * Only asked of a machine.
     *
     * @return the recipe its input slots allow, or null. Its energy is the recipe's time at the power of the first tier.
     */
    Recipe<S> nextRecipe(MachineType type, Predicate<Recipe<S>> wanted);

    /** @return the items for these ingredients, left where they are, or empty if some are missing */
    default Optional<List<S>> pick(List<RecipeType.Ingredient> ingredients) {
        return Optional.empty();
    }

    /** @return the item ScienceCore prefers for a material in a form */
    default Optional<String> preferred(String material, String form) {
        return Optional.empty();
    }

    /** @return a new stack, or null if the game has no such item */
    default S stack(String item, int count) {
        return null;
    }

    /**
     * Only asked of a generator. Uses up one fuel item.
     *
     * @return how long it burns in milliseconds, or 0 if there is none
     */
    long useFuel();

    /**
     * Only asked of a machine, to let an idle one sleep.
     *
     * @return what is in its slots, equal to an earlier answer only while nothing changed, or null if it cannot tell
     */
    default Object itemsNow() {
        return null;
    }

    /**
     * A recipe that something in the inputs belongs to, but that lacks something else.
     *
     * @param met how many of its ingredients are there in full
     */
    record Partial(int met, Recipe.Rank rank, Readout.Missing missing) {

        /** More of its ingredients are there; with as many, the recipes' own order decides. */
        public boolean closerThan(Partial other) {
            return met != other.met ? met > other.met : rank.compareTo(other.rank) < 0;
        }
    }

    /** @return the bench recipe that is closest to starting, if one lacks only part of what it takes */
    default Optional<Partial> partial(MachineType type) {
        return Optional.empty();
    }

    /** @return ids of what is in its input slots */
    default Set<String> items() {
        return Set.of();
    }

    /** @return the stacks a placer may take from, in slot order */
    default List<S> inputStacks() {
        return List.of();
    }

    /** @return whether an item just taken from the inputs is back in them */
    default boolean returnItem(S stack) {
        return false;
    }

    /** @return how many output slots hold nothing */
    default int freeOutputs() {
        return 0;
    }

    /**
     * Uses up one item from its input slots.
     *
     * @return whether there was one
     */
    default boolean useItem(String item) {
        return false;
    }

    /**
     * Only asked of a pipe.
     *
     * @return the block beside this face, or null if there is none a pipe can use now
     */
    Neighbour beside(Face face, Function<BlockPos, Tanks> tanks);

    /** Only asked of a block with addon code. */
    Surroundings around();

    /**
     * What a pipe must know of a machine's tanks.
     *
     * @param percent how large they are now
     * @param refused the listed recipes it would not run now, so a pipe brings nothing for them
     */
    record Tanks(long percent, Set<String> refused) {}

    /** Sends a translated message to a player, if online. */
    default void tell(PlayerId player, String key) {}
}
