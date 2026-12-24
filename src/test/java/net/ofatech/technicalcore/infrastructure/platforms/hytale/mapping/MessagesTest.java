package net.ofatech.technicalcore.infrastructure.platforms.hytale.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Optional;
import net.ofatech.controlcore.domain.model.material.Material;
import net.ofatech.controlcore.domain.model.text.Text;
import org.junit.jupiter.api.Test;

class MessagesTest {

    @Test
    void aListedLiquidShowsItsNameInThePlayersLanguage() {
        var water = Material.compound("controlcore:water", Text.key("controlcore.material.water", "Water"));

        assertEquals(
                "controlcore.material.water",
                Messages.material("controlcore:water", Optional.of(water)).getMessageId());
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
