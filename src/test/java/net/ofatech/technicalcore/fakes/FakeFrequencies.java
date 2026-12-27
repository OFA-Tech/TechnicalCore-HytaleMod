package net.ofatech.technicalcore.fakes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.controlcore.api.FrequenciesApi;
import net.ofatech.controlcore.domain.model.PlayerId;
import net.ofatech.controlcore.domain.model.frequency.Frequency;
import net.ofatech.controlcore.domain.result.Result;

/** Frequencies a test can populate. {@link #actingFor} limits what a player may see and use. */
public final class FakeFrequencies implements FrequenciesApi {

    private final Map<String, Frequency> frequencies = new HashMap<>();
    private PlayerId forPlayer;
    /** When set, this player sees every frequency in {@link #visibleTo}, like a real admin. */
    private PlayerId admin;

    private boolean readable = true;

    public FakeFrequencies(Frequency... frequencies) {
        for (Frequency each : frequencies) {
            this.frequencies.put(each.id(), each);
        }
    }

    public void admin(PlayerId admin) {
        this.admin = admin;
    }

    public void add(Frequency frequency) {
        frequencies.put(frequency.id(), frequency);
    }

    public void remove(String id) {
        frequencies.remove(id);
    }

    public void readable(boolean readable) {
        this.readable = readable;
    }

    @Override
    public FrequenciesApi actingFor(PlayerId player) {
        FakeFrequencies view = new FakeFrequencies();
        view.frequencies.putAll(frequencies);
        view.forPlayer = player;
        view.admin = admin;
        return view;
    }

    private boolean visible(PlayerId player, Frequency frequency) {
        return admin != null && player.equals(admin)
                || frequency.isPublic()
                || frequency.owner().equals(player);
    }

    @Override
    public List<Frequency> all() {
        return readable ? new ArrayList<>(frequencies.values()) : List.of();
    }

    @Override
    public List<Frequency> visibleTo(PlayerId player) {
        List<Frequency> result = new ArrayList<>();
        for (Frequency each : frequencies.values()) {
            if (visible(player, each)) {
                result.add(each);
            }
        }
        return result;
    }

    @Override
    public Optional<Frequency> find(String id) {
        Frequency frequency = frequencies.get(id);
        if (!readable || frequency == null) {
            return Optional.empty();
        }
        if (forPlayer != null && !visible(forPlayer, frequency)) {
            return Optional.empty();
        }
        return Optional.of(frequency);
    }

    @Override
    public boolean mayUse(PlayerId player, String id) {
        Frequency frequency = frequencies.get(id);
        return frequency != null && visible(player, frequency);
    }

    @Override
    public Result<Frequency> create(PlayerId owner, String name, boolean isPublic) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Result<Frequency> rename(String id, String name) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Result<Frequency> setPublic(String id, boolean isPublic) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Result<Void> delete(String id) {
        throw new UnsupportedOperationException();
    }
}
