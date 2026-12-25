package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.ofatech.controlcore.domain.model.hub.HubButton;
import net.ofatech.controlcore.domain.model.hub.HubElement;
import net.ofatech.controlcore.domain.model.hub.HubPage;
import net.ofatech.controlcore.domain.model.hub.HubReply;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.technicalcore.domain.model.PlayerId;

/** Our pages in ControlCore's Mod Hub, so that no command has to be typed. */
final class AdminPages {

    private static final String LINES = "technicalcore:lines";
    private static final String OPEN = "technicalcore-open-lines";

    private AdminPages() {}

    static HubPage lines(Predicate<PlayerId> admins, Consumer<PlayerId> openList) {
        return HubPage.of(
                        LINES,
                        Text.key("technicalcore.ui.linesTitle", "Lines and machines with a problem"),
                        viewer -> List.of(
                                HubElement.Paragraph.of(
                                        "technicalcore-lines-text",
                                        Text.key("technicalcore.ui.linesText", "See what stopped and resume it.")),
                                HubElement.Buttons.of(
                                        "technicalcore-lines-buttons",
                                        HubButton.of(OPEN, Text.key("technicalcore.ui.openList", "Open the list")))))
                .onlyFor(viewer -> admins.test(PlayerId.of(viewer.value())))
                .onClick(click -> {
                    PlayerId player = PlayerId.of(click.player().value());
                    if (OPEN.equals(click.elementId()) && admins.test(player)) {
                        openList.accept(player);
                    }
                    return HubReply.none();
                });
    }
}
