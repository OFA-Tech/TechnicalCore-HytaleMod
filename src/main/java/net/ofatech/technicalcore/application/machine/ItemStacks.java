package net.ofatech.technicalcore.application.machine;

/**
 * What we need to know about the game's item stacks.
 *
 * @param <S> an item stack
 */
public interface ItemStacks<S> {

    /** @return id of the item */
    String id(S stack);

    /** @return the id a pipe's filter knows the item by: for a full bucket its liquid, otherwise the item itself */
    default boolean matches(S stack, String entry) {
        return entry.equals(filterId(stack));
    }

    default String filterId(S stack) {
        return id(stack);
    }

    int count(S stack);

    /** @param count at least 1 */
    S withCount(S stack, int count);

    /** @return how many of the item one slot holds */
    int maxCount(S stack);

    /** @return whether both can be in one stack */
    boolean same(S one, S other);

    /** @return something that can be saved */
    Object write(S stack);

    /** Must throw if it cannot read the item, so the machine that holds it is kept untouched. */
    S read(Object saved);
}
