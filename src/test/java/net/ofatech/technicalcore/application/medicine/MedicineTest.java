package net.ofatech.technicalcore.application.medicine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.ofatech.technicalcore.application.medicine.Medicine.Outcome;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.game.Bottle;
import net.ofatech.technicalcore.domain.ports.game.RadiationCare;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class MedicineTest {

    private static final PlayerId PLAYER = new PlayerId(UUID.randomUUID());

    /** A player with some steps of sickness, who may be gone or dead. */
    private static final class Patient implements RadiationCare {
        int sickness;
        boolean away;
        boolean broken;
        boolean refuses;
        int treated;

        @Override
        public boolean needsMedicine(PlayerId player) {
            return !away && sickness > 0;
        }

        @Override
        public boolean treat(PlayerId player) {
            if (broken) {
                throw new IllegalStateException("boom");
            }
            if (away || refuses) {
                return false;
            }
            sickness--;
            treated++;
            return true;
        }
    }

    private static final class Pocket implements Bottle {
        int count;
        Runnable afterTake = () -> {};
        final List<String> moves = new ArrayList<>();

        Pocket(int count) {
            this.count = count;
        }

        @Override
        public boolean take() {
            if (count == 0) {
                return false;
            }
            count--;
            moves.add("take");
            afterTake.run();
            return true;
        }

        @Override
        public void giveBack() {
            count++;
            moves.add("back");
        }
    }

    private final Patient patient = new Patient();
    private final RecordingLog log = new RecordingLog();
    private final Medicine medicine = new Medicine(patient, log);

    @Test
    void oneDrinkTakesOneItemAndTreatsOnce() {
        patient.sickness = 3;
        var pocket = new Pocket(5);

        assertThat(medicine.drink(PLAYER, pocket)).isEqualTo(Outcome.TREATED);
        assertThat(pocket.count).isEqualTo(4);
        assertThat(patient.treated).isEqualTo(1);
    }

    @Test
    void withNothingToTreatTheItemIsNotTouched() {
        var pocket = new Pocket(1);

        assertThat(medicine.drink(PLAYER, pocket)).isEqualTo(Outcome.NOTHING_TO_TREAT);
        assertThat(pocket.moves).isEmpty();
    }

    @Test
    void twoDrinksInOneTickNeverShareAnItem() {
        patient.sickness = 3;
        var pocket = new Pocket(1);

        assertThat(medicine.drink(PLAYER, pocket)).isEqualTo(Outcome.TREATED);
        assertThat(medicine.drink(PLAYER, pocket)).isEqualTo(Outcome.NO_ITEM);
        assertThat(patient.treated).isEqualTo(1);
        assertThat(pocket.count).isZero();
    }

    @Test
    void twoDrinksInOneTickForOneStepOfSicknessTakeOneItem() {
        patient.sickness = 1;
        var pocket = new Pocket(2);

        medicine.drink(PLAYER, pocket);
        medicine.drink(PLAYER, pocket);

        assertThat(pocket.count).isEqualTo(1);
        assertThat(patient.treated).isEqualTo(1);
    }

    @Test
    void aPlayerWhoDiesBetweenTakingAndTreatingKeepsTheItem() {
        patient.sickness = 2;
        var pocket = new Pocket(1);
        pocket.afterTake = () -> patient.sickness = 0;

        assertThat(medicine.drink(PLAYER, pocket)).isEqualTo(Outcome.NOTHING_TO_TREAT);
        assertThat(pocket.count).isEqualTo(1);
        assertThat(patient.treated).isZero();
    }

    @Test
    void aPlayerWhoLeavesBetweenTakingAndTreatingKeepsTheItem() {
        patient.sickness = 2;
        var pocket = new Pocket(1);
        pocket.afterTake = () -> patient.away = true;

        medicine.drink(PLAYER, pocket);

        assertThat(pocket.count).isEqualTo(1);
        assertThat(patient.treated).isZero();
    }

    @Test
    void aRefusedTreatmentGivesTheItemBack() {
        patient.sickness = 1;
        patient.refuses = true;
        var pocket = new Pocket(1);

        assertThat(medicine.drink(PLAYER, pocket)).isEqualTo(Outcome.FAILED);
        assertThat(pocket.count).isEqualTo(1);
    }

    @Test
    void aFailingTreatmentGivesTheItemBackAndIsLoggedOnce() {
        patient.sickness = 1;
        patient.broken = true;
        var pocket = new Pocket(1);

        assertThat(medicine.drink(PLAYER, pocket)).isEqualTo(Outcome.FAILED);
        assertThat(medicine.drink(PLAYER, pocket)).isEqualTo(Outcome.FAILED);
        assertThat(pocket.count).isEqualTo(1);
        assertThat(log.lines).filteredOn(line -> line.startsWith("ERROR")).hasSize(1);
    }
}
