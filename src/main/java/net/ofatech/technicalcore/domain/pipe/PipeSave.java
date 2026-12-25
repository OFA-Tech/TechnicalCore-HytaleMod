package net.ofatech.technicalcore.domain.pipe;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

    public static final SaveFormat<MachineBlock<PipeSave>> FORMAT = MachineFormats.format(
            // Version 2 has priorities, spreads and amounts, which an older jar would drop.
            List.of(PipeSave::fromVersion1),
            (pipe, values) -> {
                Map<String, Object> faces = new HashMap<>();
                pipe.faces.forEach((face, setting) -> faces.put(
                        face.name(),
                        Map.of(
                                "Mode", setting.mode().name(),
                                "Ids", setting.filter().ids(),
                                "AllBut", setting.filter().allBut(),
                                "Amounts", amounts(setting.filter()),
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
        Filter filter = Filter.of(ids, false);
        for (int i = 0; i < ids.size(); i++) {
            filter = filter.withAmount(ids.get(i), ((Number) amounts.get(i)).intValue());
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

    private static Map<String, Object> fromVersion1(Map<String, Object> old) {
        Map<String, Object> faces = new HashMap<>();
        ((Map<?, ?>) old.get("Faces")).forEach((face, setting) -> {
            Map<String, Object> more = new HashMap<>();
            ((Map<?, ?>) setting).forEach((key, value) -> more.put((String) key, value));
            more.put("Amounts", Collections.nCopies(((List<?>) more.get("Ids")).size(), 0));
            more.put("Priority", 0);
            more.put("Spread", Spread.ROUND_ROBIN.name());
            faces.put((String) face, more);
        });
        Map<String, Object> values = new HashMap<>(old);
        values.put("Faces", faces);
        return values;
    }
}
