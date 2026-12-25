package net.ofatech.technicalcore.domain.machine;

import java.util.List;

/**
 * The item slots of a machine. Every call does everything or nothing.
 *
 * @param <S> an item stack
 */
public interface Slots<S> {

    /** @return whether the ingredients were taken out of the input slots */
    boolean take(List<S> ingredients);

    boolean fits(List<S> results);

    /** @return whether the results would fit into empty output slots */
    default boolean couldFit(List<S> results) {
        return true;
    }

    /** @return whether the results were put into the output slots */
    boolean add(List<S> results);

    /** @return how many items lie in the output slots */
    default long stored() {
        return 0;
    }
}
