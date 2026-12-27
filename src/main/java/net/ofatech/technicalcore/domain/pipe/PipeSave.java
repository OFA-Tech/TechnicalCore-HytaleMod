package net.ofatech.technicalcore.domain.pipe;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.save.SaveFormat;

/**
 * What a pipe saves next to its owner.
 *
 * @param faces only the faces that differ from {@link PipeFace#CONNECT}
 */
public record PipeSave(Map<Face, PipeFace> faces) {

    public static final PipeSave NEW = new PipeSave(Map.of());

    public static final SaveFormat<MachineBlock<PipeSave>> FORMAT = MachineFormats.unreleased(
            // Version 3 has set amounts beside the leave amounts, which an older jar would ignore, so it refuses
            // instead of dropping them.
            List.of(PipeSave::fromVersion1, PipeSave::fromVersion2),
            (pipe, values) -> {
                Map<String, Object> faces = new HashMap<>();
                pipe.faces.forEach((face, setting) -> faces.put(
                        face.name(),
                        Map.of(
                                "Mode", setting.mode().name(),
                                "Ids", setting.filter().ids(),
                                "AllBut", setting.filter().allBut(),
                                "Amounts", amounts(setting.filter()),
                                "SetAmounts", setAmounts(setting.filter()),
                                "Sources", notes(setting.filter(), setting.filter()::source),
                                "Kinds", notes(setting.filter(), setting.filter()::kind),
                                "Priority", setting.priority(),
                                "Spread", setting.spread().name())));
                values.put("Faces", faces);
            },
            values -> {
                Map<Face, PipeFace> faces = new EnumMap<>(Face.class);
                ((Map<?, ?>) values.get("Faces"))
                        .forEach((face, setting) -> faces.put(Face.valueOf((String) face), read((Map<?, ?>) setting)));
                return new PipeSave(faces);
            });

    public PipeSave {
        Map<Face, PipeFace> changed = new HashMap<>(faces);
        changed.values().removeIf(PipeFace.CONNECT::equals);
        faces = Map.copyOf(changed);
    }

    public PipeFace face(Face face) {
        return faces.getOrDefault(face, PipeFace.CONNECT);
    }

    public PipeSave with(Face face, PipeFace setting) {
        Map<Face, PipeFace> changed = new HashMap<>(faces);
        changed.put(face, setting);
        return new PipeSave(changed);
    }

    private static PipeFace read(Map<?, ?> setting) {
        List<String> ids =
                ((List<?>) setting.get("Ids")).stream().map(String.class::cast).toList();
        List<?> amounts = (List<?>) setting.get("Amounts");
        List<?> setAmounts = (List<?>) setting.get("SetAmounts");
        Filter filter = Filter.of(ids, false);
        for (int i = 0; i < ids.size(); i++) {
            filter = filter.withAmount(ids.get(i), ((Number) amounts.get(i)).intValue());
            filter = filter.withSetAmount(ids.get(i), ((Number) setAmounts.get(i)).intValue());
            String source = (String) ((List<?>) setting.get("Sources")).get(i);
            if (!source.isEmpty()) {
                filter = filter.withSource(ids.get(i), source);
            }
            String kind = (String) ((List<?>) setting.get("Kinds")).get(i);
            if (!kind.isEmpty()) {
                filter = filter.withKind(ids.get(i), kind);
            }
        }
        return PipeFace.of(FaceMode.valueOf((String) setting.get("Mode")), filter.withAllBut((Boolean)
                        setting.get("AllBut")))
                .withPriority(((Number) setting.get("Priority")).intValue())
                .withSpread(Spread.valueOf((String) setting.get("Spread")));
    }

    /** One number for each id. Read from the filter as "only these", so that "all but these" keeps them too. */
    private static List<Integer> amounts(Filter filter) {
        Filter only = filter.withAllBut(false);
        return only.ids().stream().map(only::amount).toList();
    }

    /** One set amount for each id, in the same "only these" view as the leave amounts. */
    private static List<Integer> setAmounts(Filter filter) {
        Filter only = filter.withAllBut(false);
        return only.ids().stream().map(only::setAmount).toList();
    }

    /** One text for each id, empty for none. */
    private static List<String> notes(Filter filter, Function<String, Optional<String>> note) {
        return filter.ids().stream().map(id -> note.apply(id).orElse("")).toList();
    }

    private static Map<String, Object> fromVersion1(Map<String, Object> old) {
        Map<String, Object> faces = new HashMap<>();
        ((Map<?, ?>) old.get("Faces")).forEach((face, setting) -> {
            Map<String, Object> more = new HashMap<>();
            ((Map<?, ?>) setting).forEach((key, value) -> more.put((String) key, value));
            more.put("Amounts", Collections.nCopies(((List<?>) more.get("Ids")).size(), 0));
            more.put("Sources", Collections.nCopies(((List<?>) more.get("Ids")).size(), ""));
            more.put("Kinds", Collections.nCopies(((List<?>) more.get("Ids")).size(), ""));
            more.put("Priority", 0);
            more.put("Spread", Spread.ROUND_ROBIN.name());
            faces.put((String) face, more);
        });
        Map<String, Object> values = new HashMap<>(old);
        values.put("Faces", faces);
        return values;
    }

    private static Map<String, Object> fromVersion2(Map<String, Object> old) {
        Map<String, Object> faces = new HashMap<>();
        ((Map<?, ?>) old.get("Faces")).forEach((face, setting) -> {
            Map<String, Object> more = new HashMap<>();
            ((Map<?, ?>) setting).forEach((key, value) -> more.put((String) key, value));
            // Old saves know no set amounts, so they load with the sets off.
            more.put("SetAmounts", Collections.nCopies(((List<?>) more.get("Ids")).size(), 0));
            faces.put((String) face, more);
        });
        Map<String, Object> values = new HashMap<>(old);
        values.put("Faces", faces);
        return values;
    }
}
