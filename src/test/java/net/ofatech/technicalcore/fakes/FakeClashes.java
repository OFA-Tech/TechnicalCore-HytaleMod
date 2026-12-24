package net.ofatech.technicalcore.fakes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.ofatech.controlcore.api.AddonTable;
import net.ofatech.controlcore.api.Clash;
import net.ofatech.controlcore.api.ClashesApi;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.controlcore.domain.model.PlayerId;
import net.ofatech.controlcore.domain.model.text.Text;

/** Follows the rule in ControlCore's API text: the higher priority wins, then the first mod id in the alphabet. */
public final class FakeClashes implements ClashesApi {

    /** The names of the tables, as an admin sees them. */
    public final List<Text> names = new ArrayList<>();

    private final Map<String, AddonTable<?>> tables = new HashMap<>();

    @Override
    public ClashesApi actingFor(PlayerId player) {
        return this;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> AddonTable<T> table(String id, Text name) {
        names.add(name);
        return (AddonTable<T>) tables.computeIfAbsent(id, key -> new Table<T>());
    }

    @Override
    public List<Clash> list() {
        return List.of();
    }

    private record Claim<T>(String modId, int priority, T entry) {}

    private static final class Table<T> implements AddonTable<T> {

        private final Map<String, List<Claim<T>>> claims = new TreeMap<>();

        @Override
        public Subscription put(String modId, String entryId, int priority, T entry) {
            List<Claim<T>> all = claims.computeIfAbsent(entryId.toLowerCase(Locale.ROOT), key -> new ArrayList<>());
            all.removeIf(claim -> claim.modId().equals(modId));
            Claim<T> added = new Claim<>(modId, priority, entry);
            all.add(added);
            all.sort(Comparator.<Claim<T>>comparingInt(claim -> -claim.priority())
                    .thenComparing(Claim::modId));
            return () -> all.remove(added);
        }

        @Override
        public Optional<T> find(String entryId) {
            return Optional.ofNullable(all().get(entryId.toLowerCase(Locale.ROOT)));
        }

        @Override
        public Map<String, T> all() {
            Map<String, T> winners = new TreeMap<>();
            claims.forEach((id, all) -> {
                if (!all.isEmpty()) {
                    winners.put(id, all.getFirst().entry());
                }
            });
            return winners;
        }
    }
}
