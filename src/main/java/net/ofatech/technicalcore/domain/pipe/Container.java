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

    /**
     * Moves from a slot into another container of the same kind. What does not fit stays, also when it fails.
     *
     * @return how much was moved
     */
    long move(int slot, long most, Container into);
}
