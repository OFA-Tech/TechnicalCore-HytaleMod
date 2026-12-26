package net.ofatech.technicalcore.application.machine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.model.PlayerInfo;

/** What the screen of a trusted list shows. */
public final class TrustList {

    private static final int OFFERED = 50;

    private TrustList() {}

    public record Row(PlayerId player, String name, boolean trusted) {}

    /** @return the trusted first, then the players online who could be added, each by name */
    public static List<Row> rows(Access access, PlayerNames names) {
        Comparator<Row> byName = Comparator.comparing(Row::name, String.CASE_INSENSITIVE_ORDER);
        List<Row> rows = new ArrayList<>(access.trusted().stream()
                .map(id -> new Row(id, names.name(id), true))
                .sorted(byName)
                .toList());
        if (access.trusted().size() < Access.TRUSTED_LIMIT) {
            names.players().online().stream()
                    .map(PlayerInfo::id)
                    .filter(id ->
                            !id.equals(access.owner()) && !access.trusted().contains(id))
                    .map(id -> new Row(id, names.name(id), false))
                    .sorted(byName)
                    .limit(OFFERED)
                    .forEach(rows::add);
        }
        return rows;
    }
}
