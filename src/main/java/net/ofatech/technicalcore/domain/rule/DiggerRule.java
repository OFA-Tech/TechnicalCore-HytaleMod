package net.ofatech.technicalcore.domain.rule;

/**
 * An addon's choice of the block a breaker or placer works on next. It cannot change blocks itself: the machine does
 * that, under its owner, only in the owner's claim and inside its own chunk. It is asked about once a second on the
 * world's thread. Code that throws, is slow or names a place out of reach stops only its own block.
 */
@FunctionalInterface
public interface DiggerRule {

    /** How far a rule may reach in each direction. */
    int REACH = 5;

    /**
     * Where to work, or why not.
     *
     * @param x blocks east of the machine
     * @param y blocks above it
     * @param z blocks south of it
     * @param because empty to work there, else a text key for the machine's screen
     */
    record Dig(int x, int y, int z, String because) {

        public Dig {
            if (because == null || !because.isEmpty()) {
                Reasons.check(because);
            }
        }

        public static Dig at(int x, int y, int z) {
            return new Dig(x, y, z, "");
        }

        public static Dig nothing(String textKey) {
            return new Dig(0, 0, 0, textKey);
        }
    }

    Dig choose(BlockView view);
}
