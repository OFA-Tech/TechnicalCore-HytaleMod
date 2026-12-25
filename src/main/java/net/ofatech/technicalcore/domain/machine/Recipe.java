package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import net.ofatech.technicalcore.domain.guard.DomainException;

/**
 * One thing a machine can make.
 *
 * @param joules energy the whole job costs
 * @param chances of each result in thousandths, empty if all of them always come
 * @param rank which of two recipes that fit is made
 * @param <S> an item stack
 */
public record Recipe<S>(List<S> ingredients, List<S> results, long joules, List<Integer> chances, Rank rank) {

    /** More ingredients come first, then more that name an exact item, then the id. */
    public record Rank(int ingredients, int exact, String id) implements Comparable<Rank> {

        @Override
        public int compareTo(Rank other) {
            if (ingredients != other.ingredients) {
                return other.ingredients - ingredients;
            }
            return exact != other.exact ? other.exact - exact : id.compareTo(other.id);
        }
    }

    public Recipe(List<S> ingredients, List<S> results, long joules) {
        this(ingredients, results, joules, List.of(), new Rank(0, 0, ""));
    }

    public Recipe {
        ingredients = List.copyOf(ingredients);
        results = List.copyOf(results);
        chances = List.copyOf(chances);
        if (joules < 1) {
            throw new DomainException("A recipe must cost energy, not " + joules);
        }
    }
}
