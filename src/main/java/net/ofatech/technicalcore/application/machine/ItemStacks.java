package net.ofatech.technicalcore.application.machine;

/**
 * What we need to know about the game's item stacks.
 *
 * @param <S> an item stack
 */
public interface ItemStacks<S> {

    /** @return id of the item */
    String id(S stack);

    /** @return something that can be saved */
    Object write(S stack);

    /** Must throw if it cannot read the item, so the machine that holds it is kept untouched. */
    S read(Object saved);
}
