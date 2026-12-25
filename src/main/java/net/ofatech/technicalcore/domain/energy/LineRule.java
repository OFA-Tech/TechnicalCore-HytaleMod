package net.ofatech.technicalcore.domain.energy;

/** How a line of one kind of power shares it out in one step. */
@FunctionalInterface
public interface LineRule {

    /**
     * Says who gives and gets how much, without changing anything. The answer is checked before anything moves, and a
     * wrong one pauses the line.
     *
     * @param load what is attached to the line
     * @param stored joules in the line
     * @param capacity what its blocks hold together
     * @param limit the most that goes in, and the most that comes out
     */
    LineFlow share(LineLoad load, long stored, long capacity, long limit);

    /** Machines take, sources fill, then stores take what is left over or give what is missing. */
    static LineRule likeElectricity() {
        return LineLoad::plan;
    }
}
