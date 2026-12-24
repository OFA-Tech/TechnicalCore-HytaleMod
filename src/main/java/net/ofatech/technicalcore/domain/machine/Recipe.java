package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import net.ofatech.technicalcore.domain.guard.DomainException;

/**
 * One thing a machine can make.
 *
 * @param joules energy the whole job costs
 * @param <S> an item stack
 */
public record Recipe<S>(List<S> ingredients, List<S> results, long joules) {

    public Recipe {
        ingredients = List.copyOf(ingredients);
        results = List.copyOf(results);
        if (joules < 1) {
            throw new DomainException("A recipe must cost energy, not " + joules);
        }
    }
}
