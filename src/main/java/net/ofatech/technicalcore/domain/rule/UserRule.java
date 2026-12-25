package net.ofatech.technicalcore.domain.rule;

/**
 * A block that uses power, such as a lamp, a gate or a charger. Both methods are called at most once a second. The same
 * rules as for {@link SourceRule} count for its code: if it throws, answers too much or is slow five times in a row,
 * its block stops.
 */
public interface UserRule {

    /**
     * @return the joules it wants until it is asked again, from 0 to what its power gives in one second. It takes them
     *     from its lines as they can give them.
     */
    long wants(BlockView view);

    /**
     * The joules it took since it was last told. They are used up: they are told once, also if this call throws.
     */
    void got(long joules, BlockView view);
}
