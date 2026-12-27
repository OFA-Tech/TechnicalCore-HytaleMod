package net.ofatech.technicalcore.domain.energy;

/**
 * How strong the sun is in a world, compared with Earth. A mod that knows its places adds one to the list of sun
 * strengths; without one every world counts as 1.
 *
 * <p>The strength multiplies daylight, which comes from the time of day unless {@link #alwaysDay} is true for the
 * world. The resulting sunlight never goes above 1,000. A strong sun can keep a panel at its rating longer, and
 * a strength of 0 gives no sunlight even in an always-day world.
 *
 * <p>If several entries are in the list, only the first one by priority, then mod id, is asked.
 */
@FunctionalInterface
public interface SunStrength {

    /**
     * Asked for a world at most once a second, on that world's thread; several worlds may ask at once. Answer at once
     * from what you already know.
     *
     * @param world the world's name
     * @return 0 to 100, where 1 is Earth; for example 0.43 for Mars and 6.7 for Mercury. Anything else, an error or an
     *     answer that takes more than 10 ms counts as 1 and is logged once.
     */
    double of(String world);

    /**
     * Asked and cached alongside {@link #of} for the same world and entry. An error or an answer that takes more than
     * 10 ms counts as false and is logged once. Each answer falls back independently.
     *
     * @param world the world's name
     * @return whether daylight is always 1,000 before strength is applied; defaults to false
     */
    default boolean alwaysDay(String world) {
        return false;
    }
}
