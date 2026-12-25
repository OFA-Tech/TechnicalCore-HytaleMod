package net.ofatech.technicalcore.fakes;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.game.PlayerData;

public final class FakePlayerData implements PlayerData {

    private final Map<String, String> values = new ConcurrentHashMap<>();
    public int flushes;
    public boolean flushFails;
    public Error flushError;

    @Override
    public Optional<String> get(PlayerId player, String key) {
        return Optional.ofNullable(values.get(player + "/" + key));
    }

    @Override
    public void put(PlayerId player, String key, String value) {
        values.put(player + "/" + key, value);
    }

    @Override
    public void remove(PlayerId player, String key) {
        values.remove(player + "/" + key);
    }

    @Override
    public void flush() {
        flushes++;
        if (flushError != null) {
            throw flushError;
        }
        if (flushFails) {
            throw new IllegalStateException("disk full");
        }
    }
}
