package net.ofatech.technicalcore.domain.machine;

import java.util.Set;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;

/**
 * Who may use and change a machine.
 *
 * @param owner who placed it, or null
 * @param closed whether the owner made it private
 * @param trusted who else may use it while it is private
 */
public record Access(PlayerId owner, boolean closed, Set<PlayerId> trusted) {

    public static final int TRUSTED_LIMIT = 16;

    public static final Access NOBODY = new Access(null, false);

    /** For a block whose saved data cannot be read: nobody knows whose it is, so it is for admins only. */
    public static final Access UNREADABLE = new Access(null, true);

    public Access {
        trusted = Set.copyOf(trusted);
    }

    public Access(PlayerId owner, boolean closed) {
        this(owner, closed, Set.of());
    }

    public Access withClosed(boolean other) {
        return new Access(owner, other, trusted);
    }

    public Access withTrusted(Set<PlayerId> other) {
        return new Access(owner, closed, other);
    }

    /** @return whether a player, or what belongs to one, may use it. Nobody is not a player. */
    public boolean allows(PlayerId player) {
        return !closed || (player != null && (player.equals(owner) || trusted.contains(player)));
    }

    /** Opening it and moving items in its slots. */
    public Result<Void> use(PlayerId player, boolean admin) {
        return admin || allows(player)
                ? Result.success()
                : refused(Error.forbidden("Machine.Private", "This machine is private"));
    }

    /** Settings, upgrades and making it private. */
    public Result<Void> change(PlayerId player, boolean admin) {
        return admin || player.equals(owner)
                ? Result.success()
                : refused(Error.forbidden("Machine.NotOwner", "Only the owner can change this machine"));
    }

    /**
     * Breaking it, by hand, with a tool or by a moving machine. Claims and protection mods are asked as well.
     *
     * @param player who breaks it, or null if it is no player
     */
    public Result<Void> breakBlock(PlayerId player, boolean admin) {
        return !closed || admin || (player != null && player.equals(owner))
                ? Result.success()
                : refused(Error.forbidden(
                        "Machine.PrivateBreak", "This machine is private. Only its owner or an admin can break it"));
    }

    private Result<Void> refused(Error otherwise) {
        return Result.failure(
                this == UNREADABLE
                        ? Error.forbidden(
                                "Machine.Unreadable",
                                "The data of this block cannot be read. Only an admin can use or break it")
                        : otherwise);
    }

    /**
     * Checked again on every click, because the screen may be older than the world.
     *
     * @param opened the machine the screen was opened for
     * @param current the machine at that position now, or null
     */
    public static Result<Void> click(Object opened, Object current, double distance, double reach) {
        if (current == null || current != opened) {
            return Result.failure(Error.notFound("Machine.Gone", "This machine is no longer there"));
        }
        // Written so that a distance that is not a number is refused.
        return distance <= reach
                ? Result.success()
                : Result.failure(Error.forbidden("Machine.TooFar", "You are too far away"));
    }
}
