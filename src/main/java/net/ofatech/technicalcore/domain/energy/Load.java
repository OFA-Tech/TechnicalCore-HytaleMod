package net.ofatech.technicalcore.domain.energy;

/** Everything attached to a line for one step, and the rule that shares its power. */
@FunctionalInterface
public interface Load {

    /**
     * Calculates one step without changing anything on the line.
     *
     * @param stored joules in the line
     * @param capacity what its blocks hold together: joules, or joules per degree for heat
     * @param limit the most the line carries in this step, counted once for what goes in and once for what goes out
     */
    LineFlow plan(long stored, long capacity, long limit);
}
