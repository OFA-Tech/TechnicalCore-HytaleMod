package net.ofatech.technicalcore.fakes;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.ofatech.technicalcore.domain.ports.system.Log;

public final class RecordingLog implements Log {

    public boolean errorFails;

    public final List<String> lines = new CopyOnWriteArrayList<>();

    @Override
    public void debug(String message) {
        lines.add("DEBUG " + message);
    }

    @Override
    public void info(String message) {
        lines.add("INFO " + message);
    }

    /** Makes a warning fail, the only way found to make loading a block fail. */
    public boolean warnFails;

    /** Makes the next error fail, to stand for something that breaks while a failure is handled. */
    public boolean nextErrorFails;

    @Override
    public void warn(String message) {
        if (warnFails) {
            throw new IllegalStateException("the log is broken");
        }
        lines.add("WARN " + message);
    }

    @Override
    public void error(String message, Throwable cause) {
        if (errorFails) {
            throw new IllegalStateException("no log");
        }
        if (nextErrorFails) {
            nextErrorFails = false;
            throw new IllegalStateException("broken log");
        }
        lines.add("ERROR " + message + ": " + cause);
    }

    public boolean contains(String text) {
        return lines.stream().anyMatch(line -> line.contains(text));
    }
}
