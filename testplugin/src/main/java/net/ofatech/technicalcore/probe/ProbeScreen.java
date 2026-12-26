package net.ofatech.technicalcore.probe;

import com.hypixel.hytale.server.core.command.system.CommandManager;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.ofatech.controlcore.domain.model.PlayerId;
import net.ofatech.controlcore.domain.model.hub.HubButton;
import net.ofatech.controlcore.domain.model.hub.HubElement;
import net.ofatech.controlcore.domain.model.hub.HubPage;
import net.ofatech.controlcore.domain.model.hub.HubReply;
import net.ofatech.controlcore.domain.model.text.Text;

/** The probe's commands as buttons in ControlCore's Mod Hub. A button runs the command as the player who presses it. */
final class ProbeScreen {

    /** Button label to command line. {place} and {values} are the two fields. */
    static final Map<String, String> BUTTONS = buttons();

    private final Map<PlayerId, String> places = new ConcurrentHashMap<>();
    private final Map<PlayerId, String> values = new ConcurrentHashMap<>();
    private final Map<PlayerId, String> worlds = new ConcurrentHashMap<>();
    private final Predicate<PlayerId> allowed;
    private final Supplier<List<String>> worldNames;
    private final BiConsumer<PlayerId, String> run;

    ProbeScreen(Predicate<PlayerId> allowed, Supplier<List<String>> worldNames, BiConsumer<PlayerId, String> run) {
        this.allowed = allowed;
        this.worldNames = worldNames;
        this.run = run;
    }

    /** Runs the command the way typing it would: same permission check, answers in chat. */
    static void asPlayer(UUID id, String line) {
        PlayerRef player = Universe.get().getPlayer(id);
        if (player != null) {
            CommandManager.get().handleCommand(player, line);
        }
    }

    HubPage page() {
        return HubPage.of("technicalcoreprobe:checks", Text.of("TechnicalCore probe"), this::content)
                .onlyFor(allowed)
                .onClick(click -> {
                    PlayerId player = click.player();
                    if (!allowed.test(player)) {
                        return HubReply.none();
                    }
                    String value = click.value().orElse("").strip();
                    switch (click.elementId()) {
                        case "place" -> places.put(player, value);
                        case "values" -> values.put(player, value);
                        case "world" -> worlds.put(player, value);
                        default -> {
                            return press(player, click.elementId());
                        }
                    }
                    return HubReply.none();
                });
    }

    private HubReply press(PlayerId player, String label) {
        String line = BUTTONS.get(label);
        if (line == null) {
            return HubReply.none();
        }
        String place = places.getOrDefault(player, "");
        String typed = values.getOrDefault(player, "");
        if (line.contains("{place}") && place.isEmpty() || line.contains("{values}") && typed.isEmpty()) {
            return HubReply.of(Text.of("Type the field above and press Save first."));
        }
        String world = worlds.getOrDefault(player, "");
        run.accept(
                player,
                line.replace("{place}", place).replace("{values}", typed)
                        + (world.isEmpty() ? "" : " --world=" + world));
        return HubReply.of(Text.of("Sent. The answer is in the chat."));
    }

    private List<HubElement> content(PlayerId player) {
        Map<String, Text> options = new LinkedHashMap<>();
        options.put("", Text.of("My world"));
        worldNames.get().forEach(name -> options.put(name, Text.of(name)));
        List<HubElement> elements = new ArrayList<>();
        elements.add(HubElement.Field.of("place", Text.of("Place: X Y Z"), places.getOrDefault(player, ""), 40));
        elements.add(HubElement.Field.of("values", Text.of("Write: energy burn. Ship, water: word or blocks"), values.getOrDefault(player, ""), 30));
        elements.add(HubElement.Dropdown.of("world", Text.of("World"), worlds.getOrDefault(player, ""), options));
        int row = 0;
        for (List<String> labels : chunks(List.copyOf(BUTTONS.keySet()), 3)) {
            elements.add(new HubElement.Buttons(
                    "buttons" + row++,
                    labels.stream()
                            .map(label -> {
                                HubButton button = HubButton.of(label, Text.of(label));
                                // It overwrites a whole area, and a press is easier to make than typing.
                                return label.equals("Fill area")
                                        ? new HubButton(label, button.label(), button.unavailable(), true)
                                        : button;
                            })
                            .toList()));
        }
        return elements;
    }

    private static List<List<String>> chunks(List<String> all, int size) {
        List<List<String>> chunks = new ArrayList<>();
        for (int from = 0; from < all.size(); from += size) {
            chunks.add(all.subList(from, Math.min(from + size, all.size())));
        }
        return chunks;
    }

    private static Map<String, String> buttons() {
        Map<String, String> buttons = new LinkedHashMap<>();
        buttons.put("Read block", "tcprobe read {place}");
        buttons.put("Write block", "tcprobe write {place} {values}");
        buttons.put("Cancel unload: on", "tcprobe unloadmode true");
        buttons.put("Cancel unload: off", "tcprobe unloadmode false");
        buttons.put("Give test items", "tcprobe items");
        buttons.put("Show held item", "tcprobe held");
        buttons.put("Open slots", "tcprobe slots");
        buttons.put("List recipes", "tcprobe recipes");
        buttons.put("Open screen", "tcprobe screen");
        buttons.put("Place event", "tcprobe placeevent");
        buttons.put("Measure: on", "tcprobe cost true");
        buttons.put("Measure: off", "tcprobe cost false");
        buttons.put("Fill area", "tcprobe fill {place}");
        buttons.put("Show around", "tcprobe around {place}");
        buttons.put("Ship: list", "tcprobe ship");
        buttons.put("Ship: make", "tcprobe ship make {values}");
        buttons.put("Ship: move", "tcprobe ship move {values}");
        buttons.put("Ship: remove", "tcprobe ship remove");
        buttons.put("Water: list", "tcprobe water");
        buttons.put("Water: place", "tcprobe water place {values}");
        buttons.put("Water: remove", "tcprobe water remove");
        buttons.put("Look line", "tcprobe look");
        buttons.put("Label", "tcprobe label");
        return buttons;
    }
}
