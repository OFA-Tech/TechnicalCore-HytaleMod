package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.Job;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineData;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.save.SavedData;
import org.bson.BsonBinary;
import org.bson.BsonDocument;
import org.bson.BsonNull;
import org.junit.jupiter.api.Test;

class BsonValuesTest {

    @Test
    void aMachineWithARunningJobComesBackTheSame() {
        var format = MachineFormats.<String>machine(item -> item, String.class::cast);
        var machine = new MachineBlock<>(
                "mymod:crusher",
                new Access(PlayerId.of(new UUID(1, 2)), true),
                new MachineData<>(
                        2,
                        List.of("speed"),
                        List.of("iron"),
                        700,
                        List.of(new Job<>(List.of("ore"), List.of("bar"), 900, 30))));
        SavedData saved = format.write(machine);

        BsonDocument document =
                BsonDocument.parse(BsonValues.write(saved.values()).toJson());

        assertThat(format.read(new SavedData(saved.version(), BsonValues.read(document)))
                        .value()
                        .value())
                .isEqualTo(machine);
    }

    @Test
    void everyKindOfNumberKeepsItsType() {
        Map<String, Object> values =
                Map.of("Int", 3, "Long", 4_000_000_000L, "SmallLong", 5L, "Double", 1.5, "Yes", true);

        assertThat(BsonValues.read(BsonValues.write(values))).isEqualTo(values);
    }

    @Test
    void valuesWeDoNotKnowAreWrittenBackUntouched() {
        BsonDocument document = new BsonDocument("Null", BsonNull.VALUE)
                .append("Binary", new BsonBinary(new byte[] {1, 2}))
                .append("Inner", new BsonDocument("Null", BsonNull.VALUE));

        SavedData saved = new SavedData(9, BsonValues.read(document));

        assertThat(BsonValues.write(saved.values())).isEqualTo(document);
    }
}
