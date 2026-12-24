package net.ofatech.technicalcore.domain.rotation;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.rotation.LineSpeed.State;

/**
 * Chooses the speed of a line whose gears fit. Everything is converted to its slowest part.
 *
 * @param engines in position order
 * @param load joules per turn
 * @param fastest the part that turns fastest
 * @param doublings how often the speed doubles from the slowest to the fastest part
 */
record SpeedChoice(List<Pull> engines, long load, BlockPos fastest, int doublings) {

    /**
     * An engine as the slowest part feels it.
     *
     * @param direction compared with the first part of the line
     * @param rated the most joules per turn it can ever give
     * @param force joules per turn it gives now
     */
    record Pull(BlockPos pos, int direction, long rated, long force, long topSpeed) {}

    LineSpeed choose() {
        long forward = rated(1);
        long backward = rated(-1);
        if (forward == backward && forward > 0) {
            return LineSpeed.still(
                    State.TIED,
                    0,
                    0,
                    load,
                    Stream.of(first(1), first(-1)).sorted().toList());
        }
        int direction = Long.compare(forward, backward);
        List<Pull> running = engines.stream()
                .filter(engine -> engine.direction() == direction && engine.force() > 0)
                .toList();
        if (running.isEmpty()) {
            return LineSpeed.still(State.NO_FORCE, direction, 0, load, List.of());
        }
        long most = 0;
        List<Long> speeds = running.stream()
                .map(Pull::topSpeed)
                .filter(speed -> speed << doublings <= LineSpeed.MAX_RPM * LineSpeed.ONE_RPM)
                .distinct()
                .sorted(Comparator.reverseOrder())
                .toList();
        for (long speed : speeds) {
            most = running.stream()
                    .filter(engine -> engine.topSpeed() >= speed)
                    .mapToLong(Pull::force)
                    .sum();
            if (most >= load) {
                return new LineSpeed(State.TURNING, speed, direction, most, load, List.of());
            }
        }
        return speeds.isEmpty()
                ? LineSpeed.still(State.TOO_FAST, direction, 0, load, List.of(fastest))
                : LineSpeed.still(State.OVERLOADED, direction, most, load, List.of());
    }

    private long rated(int direction) {
        return engines.stream()
                .filter(engine -> engine.direction() == direction)
                .mapToLong(Pull::rated)
                .sum();
    }

    private BlockPos first(int direction) {
        return engines.stream()
                .filter(engine -> engine.direction() == direction)
                .map(Pull::pos)
                .findFirst()
                .orElseThrow();
    }
}
