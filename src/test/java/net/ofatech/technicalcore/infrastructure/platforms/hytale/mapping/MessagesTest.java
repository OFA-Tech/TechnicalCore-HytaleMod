package net.ofatech.technicalcore.infrastructure.platforms.hytale.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Optional;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.sciencecore.domain.model.material.Material;
import org.junit.jupiter.api.Test;

class MessagesTest {

    @Test
    void aListedLiquidShowsItsNameInThePlayersLanguage() {
        var water = Material.compound("sciencecore:water", Text.key("sciencecore.material.water", "Water"));

        assertEquals(
                "sciencecore.material.water",
                Messages.material("sciencecore:water", Optional.of(water)).getMessageId());
    }

    @Test
    void aNameWithoutTranslationIsShownAsItIs() {
        var diesel = Material.compound("mymod:diesel", Text.of("Diesel"));

        var shown = Messages.material("mymod:diesel", Optional.of(diesel));

        assertNull(shown.getMessageId());
        assertEquals("Diesel", shown.getRawText());
    }

    @Test
    void aLiquidWhoseModIsGoneIsShownByItsId() {
        assertEquals(
                "gonemod:fuel",
                Messages.material("gonemod:fuel", Optional.empty()).getRawText());
    }
}
