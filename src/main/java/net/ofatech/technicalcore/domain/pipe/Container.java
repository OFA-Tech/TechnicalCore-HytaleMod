package net.ofatech.technicalcore.domain.pipe;

/** A block a pipe can take from or put into. Valid only during the step it was found in. */
public interface Container {

    /** @return equal for every block of the same container, such as both halves of a large chest */
    Object identity();

    /** @return the id of the content kind, such as {@link ContentKind#ITEMS} */
    String cargo();

    int slots();

    /** @return what can be taken out of the slot now, by the id filters use, or null */
    String offered(int slot);

    /** @return whether a {@code #} entry of a filter names what the slot offers. Only items have tags. */
    default boolean offeredMatches(int slot, String entry) {
        return entry.equals(offered(slot));
    }

    /**
     * What a filter amount is compared with.
     *
     * @param into true for the side a pipe fills, false for the side it takes from
     * @return how much the entry names there, counting no further than {@code upTo}; -1 if this block cannot be counted,
     *     so nothing moves where an amount is set
     */
    default long count(String entry, boolean into, long upTo) {
        return -1;
    }

    /**
     * Moves from a slot into another container of the same kind. What does not fit stays, also when it fails.
     *
     * @return how much was moved
     */
    long move(int slot, long most, Container into);
}
