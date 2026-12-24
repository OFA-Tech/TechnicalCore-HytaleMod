package net.ofatech.technicalcore.application.machine;

import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Recipe;
import net.ofatech.technicalcore.domain.machine.Slots;
import net.ofatech.technicalcore.domain.pipe.Container;
import net.ofatech.technicalcore.domain.save.SavedData;

/**
 * What the game gives one of our blocks.
 *
 * @param <S> an item stack
 */
public interface BlockHost<S> {

    /** Puts the data into the block, so the game saves it together with the items in its slots. */
    void save(SavedData data);

    /** Only asked of a machine. */
    Slots<S> slots();

    /**
     * Only asked of a machine.
     *
     * @return the recipe its input slots allow, or null. Its energy is the recipe's time at the power of the first tier.
     */
    Recipe<S> nextRecipe(MachineType type);

    /**
     * Only asked of a generator. Uses up one fuel item.
     *
     * @return how long it burns in milliseconds, or 0 if there is none
     */
    long useFuel();

    /**
     * Only asked of a pipe.
     *
     * @return the container beside this face, or null if there is none a pipe can use now
     */
    Container beside(Face face);
}
