package net.ofatech.technicalcore.domain.rule;

/**
 * Decides how much a source gives, for example from the sun or the wind. It runs on the thread of the block's world, and
 * several worlds can call the same object at once, so it must keep nothing. If it throws, answers null or is slow five
 * times in a row, its block stops.
 */
@FunctionalInterface
public interface SourceRule {

    /**
     * Asked at most once every 5 seconds.
     *
     * @return how much of its highest power it gives now, or why it gives none
     */
    Share share(BlockView view);
}
