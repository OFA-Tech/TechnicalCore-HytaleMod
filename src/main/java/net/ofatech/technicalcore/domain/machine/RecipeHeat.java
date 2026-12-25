package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.energy.HeatLoad;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * The heat of a recipe.
 *
 * @param needs the job takes heat only from a line hotter than this many °C, 0 if it asks for no temperature
 * @param gives joules of heat the job gives off when its results are delivered
 * @param givenCelsius how hot that heat is, 0 if it gives none
 */
public record RecipeHeat(int needs, long gives, int givenCelsius) {

    /** The hottest a recipe gives off, as the electric heater. */
    public static final int MAX_GIVEN = 600;

    public static final RecipeHeat NONE = new RecipeHeat(0, 0, 0);

    public RecipeHeat {
        Guard.inRange(needs, 0, 1_000_000, "needs");
        Guard.inRange(gives, 0, Cable.MAX, "gives");
        if (gives == 0 ? givenCelsius != 0 : givenCelsius <= HeatLoad.AIR || givenCelsius > MAX_GIVEN) {
            throw new DomainException("Heat is given off above " + HeatLoad.AIR + " and at most " + MAX_GIVEN
                    + " °C, not at " + givenCelsius);
        }
        if (needs > 0 && givenCelsius > needs) {
            throw new DomainException("A recipe cannot give off heat hotter than it needs: it needs more than " + needs
                    + " °C and gives " + givenCelsius);
        }
    }
}
