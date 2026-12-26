package net.ofatech.technicalcore.application.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.MachineSettings;
import net.ofatech.technicalcore.domain.machine.Pasted;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.result.Result;

/** What one use of the wrench does, and what each player copied last. */
public final class Wrench {

    public enum Action {
        COPY,
        PASTE,
        /** Opens or closes the face that was clicked. */
        FACE
    }

    // shortcut: kept in memory, so a restart forgets it; put it on the item if players ask for that
    private final Map<PlayerId, MachineSettings> copied = new ConcurrentHashMap<>();

    /** @return the translation keys of what to tell the player */
    public <S> Result<List<String>> use(
            Action action, MachineActions.Visitor visitor, MachineActions<S> block, Face face) {
        return switch (action) {
            case COPY ->
                block.copy(visitor).map(settings -> {
                    copied.put(visitor.player(), settings);
                    return List.of(key("copied"));
                });
            case PASTE -> block.paste(visitor, copied.get(visitor.player())).map(Wrench::told);
            case FACE -> block.toggleFace(visitor, face).map(open -> List.of(key(open ? "face_open" : "face_closed")));
        };
    }

    private static List<String> told(Pasted left) {
        List<String> keys = new ArrayList<>(List.of(key("pasted")));
        if (left.faces()) {
            keys.add(key("left_faces"));
        }
        if (left.sides()) {
            keys.add(key("left_sides"));
        }
        if (left.run()) {
            keys.add(key("left_run"));
        }
        if (left.switchLink()) {
            keys.add(key("left_switch"));
        }
        return keys;
    }

    private static String key(String name) {
        return "technicalcore.wrench." + name;
    }
}
