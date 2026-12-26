package net.ofatech.technicalcore.domain.machine;

import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.signal.Run;

/**
 * What a picked-up machine keeps in its item.
 *
 * @param sides only what was set by channel
 * @param switchAt where its switch stands, or null
 */
public record Setup(Set<Face> closed, Map<String, Map<Face, SideMode>> sides, Run run, BlockAddress switchAt) {

    public boolean isNew() {
        return closed.isEmpty() && sides.isEmpty() && run == Run.ALWAYS && switchAt == null;
    }
}
