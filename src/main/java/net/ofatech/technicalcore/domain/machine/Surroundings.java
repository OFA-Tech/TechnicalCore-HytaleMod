package net.ofatech.technicalcore.domain.machine;

import java.util.Optional;
import net.ofatech.technicalcore.domain.line.Face;

/** What is around a block right now. It never loads an area: what is not loaded counts as not there. */
public interface Surroundings {

    /**
     * A liquid beside a block.
     *
     * @param id the material's id, for example {@code sciencecore:water}
     * @param flowing false for a still source
     */
    record Liquid(String id, boolean flowing) {}

    /** @return daylight from the time of day, 0 to 1,000, or 1,000 in a world marked always-day by a mod */
    int daylight();

    /**
     * What a solar panel goes by: the {@link #daylight} times how strong the sun is in this world, never above 1,000.
     * The same as the daylight unless a mod added a sun strength.
     */
    default int sunlight() {
        return daylight();
    }

    /** @return whether nothing opaque is above the block */
    boolean openSky();

    /** @return the block's height in the world */
    int height();

    Optional<Liquid> liquid(Face face);

    /** @return the id of the block type beside, empty for air */
    default Optional<String> block(Face face) {
        return Optional.empty();
    }
}
