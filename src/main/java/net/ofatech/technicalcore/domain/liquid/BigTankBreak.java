package net.ofatech.technicalcore.domain.liquid;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.result.Result;

/** The liquid check for a break or replacement, independent of player permissions. */
public final class BigTankBreak {
    private BigTankBreak() {}

    /**
     * @param possibleMains all candidate positions for the target under the supplied footprint, including the target
     *     itself when it is a main; do not filter out mains that lost their shape or holdings
     * @param readMain reads without loading or changing anything; failure means unknown or unreadable, and an empty
     *     optional means the position is known not to be a main that can protect this target
     */
    public static boolean allows(List<BlockPos> possibleMains, Function<BlockPos, Result<Optional<Tank>>> readMain) {
        for (BlockPos at : possibleMains) {
            Result<Optional<Tank>> main = readMain.apply(at);
            if (main.isFailure()
                    || main.value().filter(tank -> tank.data().amount() > 0).isPresent()) {
                return false;
            }
        }
        return true;
    }
}
