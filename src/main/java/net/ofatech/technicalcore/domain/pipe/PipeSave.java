package net.ofatech.technicalcore.domain.pipe;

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
            (pipe, values) -> {
                Map<String, Object> faces = new HashMap<>();
                pipe.faces.forEach((face, setting) -> faces.put(
                        face.name(),
                        Map.of(
                                "Mode", setting.mode().name(),
                                "Ids", setting.filter().ids(),
                                "AllBut", setting.filter().allBut())));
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
        return new PipeFace(
                FaceMode.valueOf((String) setting.get("Mode")), new Filter(ids, (Boolean) setting.get("AllBut")));
    }
}
