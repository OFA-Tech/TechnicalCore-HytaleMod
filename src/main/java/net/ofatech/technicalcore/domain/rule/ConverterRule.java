package net.ofatech.technicalcore.domain.rule;

/**
 * Slows a converter down. It cannot change the share of the energy that is kept, and never handles energy itself. The
 * same rules as for {@link SourceRule} count for its code.
 */
@FunctionalInterface
public interface ConverterRule {

    /**
     * Asked at most once a second.
     *
     * @return how much of its highest power it takes in now, or why it takes none
     */
    Share share(BlockView view);
}
