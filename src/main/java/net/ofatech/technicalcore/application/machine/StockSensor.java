package net.ofatech.technicalcore.application.machine;

import java.util.List;
import java.util.function.UnaryOperator;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.save.SaveFormat;
import net.ofatech.technicalcore.domain.signal.StockReading;

record StockSensor(long low, long high, boolean on, String frequency) {
    static final StockSensor EMPTY = new StockSensor(0, 0, false, "");

    static final SaveFormat<MachineBlock<StockSensor>> FORMAT = MachineFormats.format(
            List.of(UnaryOperator.identity()),
            (data, values) -> {
                values.put("Low", data.low());
                values.put("High", data.high());
                values.put("On", data.on());
                if (!data.frequency().isEmpty()) {
                    values.put("Frequency", data.frequency());
                }
            },
            values -> new StockSensor(
                    ((Number) values.get("Low")).longValue(),
                    ((Number) values.get("High")).longValue(),
                    (Boolean) values.get("On"),
                    (String) values.getOrDefault("Frequency", "")));

    StockSensor {
        if (!valid(low, high)) {
            throw new DomainException("Stock sensor thresholds must satisfy 0 <= low <= high <= 1000000000");
        }
    }

    StockSensor withFrequency(String next) {
        return new StockSensor(low, high, on, next);
    }

    static boolean valid(long low, long high) {
        return 0 <= low && low <= high && high <= 1_000_000_000;
    }

    boolean next(StockReading reading) {
        Long amount = reading.amount();
        if (amount == null) {
            return on;
        }
        return on ? amount <= high * reading.perUnit() : amount < low * reading.perUnit();
    }
}
