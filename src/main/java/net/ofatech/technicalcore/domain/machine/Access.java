package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;

/**
 * Who may use and change a machine.
 *
 * @param owner who placed it, or null
 * @param closed whether the owner made it private
 */
public record Access(PlayerId owner, boolean closed) {

    public static final Access NOBODY = new Access(null, false);

    /** Opening it and moving items in its slots. */
    public Result<Void> use(PlayerId player, boolean admin) {
        return !closed || admin || player.equals(owner)
                ? Result.success()
                : Result.failure(Error.forbidden("Machine.Private", "This machine is private"));
    }

    /** Settings, upgrades and making it private. */
    public Result<Void> change(PlayerId player, boolean admin) {
        return admin || player.equals(owner)
                ? Result.success()
                : Result.failure(Error.forbidden("Machine.NotOwner", "Only the owner can change this machine"));
    }

    /**
     * Breaking it, by hand, with a tool or by a moving machine. Claims and protection mods are asked as well.
     *
     * @param player who breaks it, or null if it is no player
     */
    public Result<Void> breakBlock(PlayerId player, boolean admin) {
        return !closed || admin || (player != null && player.equals(owner))
                ? Result.success()
                : Result.failure(Error.forbidden(
                        "Machine.PrivateBreak", "This machine is private. Only its owner or an admin can break it"));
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
