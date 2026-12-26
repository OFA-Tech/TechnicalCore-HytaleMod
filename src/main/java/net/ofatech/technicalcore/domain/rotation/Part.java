package net.ofatech.technicalcore.domain.rotation;

import java.util.EnumMap;
import java.util.Map;
import net.ofatech.technicalcore.domain.line.Face;

/**
 * One turning block. All of it turns at one speed, counted along the positive direction of its axis, so a gearbox passes
 * the same speed to all six sides.
 *
 * @param joints what each face that can connect is
 * @param large whether its teeth are those of a large gear
 */
public record Part(Map<Face, Joint> joints, boolean large) {

    /** Faces of the same kind connect. */
    public enum Joint {
        /** Passes the speed on unchanged. */
        SHAFT,
        /** The teeth of gears around one axis. They turn the neighbour the other way. */
        TEETH_X,
        TEETH_Y,
        TEETH_Z
    }

    public enum Axis {
        X(Face.EAST, Joint.TEETH_X),
        Y(Face.UP, Joint.TEETH_Y),
        Z(Face.SOUTH, Joint.TEETH_Z);

        private final Face end;
        private final Joint teeth;

        Axis(Face end, Joint teeth) {
            this.end = end;
            this.teeth = teeth;
        }

        /** @return the axis this face points along */
        public static Axis of(Face face) {
            return switch (face) {
                case EAST, WEST -> X;
                case UP, DOWN -> Y;
                case SOUTH, NORTH -> Z;
            };
        }

        /** @return the face at the positive end of this axis */
        public Face end() {
            return end;
        }
    }

    public Part {
        joints = Map.copyOf(joints);
    }

    public static Part shaft(Axis axis) {
        return new Part(Map.of(axis.end, Joint.SHAFT, axis.end.opposite(), Joint.SHAFT), false);
    }

    /** A block with a shaft on one side only. */
    public static Part end(Face face) {
        return new Part(Map.of(face, Joint.SHAFT), false);
    }

    public static Part gear(Axis axis, boolean large) {
        Map<Face, Joint> joints = new EnumMap<>(Face.class);
        for (Face face : Face.values()) {
            joints.put(face, face == axis.end || face == axis.end.opposite() ? Joint.SHAFT : axis.teeth);
        }
        return new Part(joints, large);
    }

    public static Part gearbox() {
        Map<Face, Joint> joints = new EnumMap<>(Face.class);
        for (Face face : Face.values()) {
            joints.put(face, Joint.SHAFT);
        }
        return new Part(joints, false);
    }
}
