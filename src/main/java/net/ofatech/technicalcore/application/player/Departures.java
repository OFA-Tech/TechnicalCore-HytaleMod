package net.ofatech.technicalcore.application.player;

/** Hytale reports a removal of the same player more than once, and a late report may find them connected again. */
public final class Departures {

    private Departures() {}

    /**
     * @param gone the connection the game reports as removed
     * @param current the connection the game has for that player now, or null
     * @return whether the player left: not if the game has another connection for them by now
     */
    public static boolean left(Object gone, Object current) {
        return current == null || gone == current;
    }
}
