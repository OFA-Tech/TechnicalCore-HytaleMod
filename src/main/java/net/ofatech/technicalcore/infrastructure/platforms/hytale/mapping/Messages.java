package net.ofatech.technicalcore.infrastructure.platforms.hytale.mapping;

import com.hypixel.hytale.server.core.Message;
import net.ofatech.technicalcore.domain.result.Error;

public final class Messages {

    private static final String ERROR_COLOR = "#ff5555";

    private Messages() {}

    public static Message text(String text) {
        return Message.raw(text);
    }

    public static Message error(String text) {
        return Message.raw(text).color(ERROR_COLOR);
    }

    /** Refusals of machines have a text in every language, see {@code technicalcore.lang}. */
    public static Message error(Error error) {
        return error.code().startsWith("Machine.")
                ? Message.translation("technicalcore.error." + error.code()).color(ERROR_COLOR)
                : error(error.description());
    }
}
