package net.ofatech.technicalcore.domain.energy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.line.Line;

/**
 * One kind of power in one block grid: its lines and the devices that touch them. Not thread safe: use it on the world
 * thread.
 */
public final class PowerGrid {

    private record Attached(Device device, Set<Face> in, Set<Face> out) {}

    /** A device that a line reaches through faces that only let power one way. */
    private record OneWay(Device device, boolean in, boolean out) implements Device {
        @Override
        public long demand() {
            return in ? device.demand() : 0;
        }

        @Override
        public void receive(long joules) {
            device.receive(joules);
        }

        @Override
        public long offer() {
            return out ? device.offer() : 0;
        }

        @Override
        public void take(long joules) {
            device.take(joules);
        }

        @Override
        public int celsius() {
            return device.celsius();
        }

        @Override
        public int offerCelsius() {
            return device.offerCelsius();
        }

        @Override
        public LineLoad.Battery battery(Step step) {
            return in && out ? device.battery(step) : null;
        }

        @Override
        public void change(long joules) {
            device.change(joules);
        }
    }

    private final EnergyLines lines;
    private final Map<BlockPos, Attached> devices = new HashMap<>();
    private final Map<Line, List<Device>> devicesOf = new HashMap<>();

    private final boolean heat;
    /** An addon's rule, checked, or null for the ready-made sharing. */
    private final LineRule rule;

    private long knownVersion;
    private Step last;

    private PowerGrid(boolean heat, LineRule rule) {
        this.heat = heat;
        this.rule = rule;
        lines = new EnergyLines(heat);
    }

    public static PowerGrid electricity() {
        return new PowerGrid(false, null);
    }

    public static PowerGrid heat() {
        return new PowerGrid(true, null);
    }

    /** The lines of an addon's kind. Each answer of the rule is checked before anything moves. */
    public static PowerGrid of(LineRule rule) {
        return new PowerGrid(false, rule);
    }

    public EnergyLines lines() {
        return lines;
    }

    /** @param openFaces the faces a cable can connect to */
    public void attach(BlockPos pos, Device device, Set<Face> openFaces) {
        attach(pos, device, openFaces, openFaces);
    }

    /** @param in the faces it takes through; @param out the faces it gives through */
    public void attach(BlockPos pos, Device device, Set<Face> in, Set<Face> out) {
        if (devices.putIfAbsent(pos, new Attached(device, Set.copyOf(in), Set.copyOf(out))) != null) {
            throw new DomainException("There is already a device at " + pos);
        }
        changedAt(pos);
    }

    /** Changes the faces of an attached device that a cable can connect to. */
    public void setFaces(BlockPos pos, Set<Face> openFaces) {
        setFaces(pos, openFaces, openFaces);
    }

    public void setFaces(BlockPos pos, Set<Face> in, Set<Face> out) {
        devices.computeIfPresent(
                pos, (key, attached) -> new Attached(attached.device(), Set.copyOf(in), Set.copyOf(out)));
        changedAt(pos);
    }

    public void detach(BlockPos pos) {
        devices.remove(pos);
        changedAt(pos);
    }

    /** @return the lines that an error paused in this step */
    public List<Line> step(int millis) {
        Step step = last == null ? Step.first(millis) : last.next(millis);
        last = step;
        lines.update();
        if (knownVersion != lines.version()) {
            knownVersion = lines.version();
            devicesOf.clear();
        }
        return lines.step(step, new DevicePorts(step));
    }

    /** A line that was paused by a faulty device tries again, because removing it is often the repair. */
    private void changedAt(BlockPos pos) {
        devicesOf.clear();
        lines.touch();
        for (Face face : Face.values()) {
            Line line = lines.lineAt(pos.next(face));
            if (line != null) {
                lines.resume(line);
            }
        }
    }

    /** @return the lines an attached device can take from */
    public List<Line> linesAt(BlockPos pos) {
        Attached device = devices.get(pos);
        List<Line> found = new ArrayList<>();
        if (device != null) {
            for (Face face : device.in()) {
                BlockPos next = pos.next(face);
                Line line = lines.lineAt(next);
                if (line != null && lines.openFaces(next).contains(face.opposite())) {
                    found.add(line);
                }
            }
        }
        return found;
    }

    private List<Device> find(Line line) {
        Map<BlockPos, OneWay> found = new LinkedHashMap<>();
        for (BlockPos cable : line.members().stream().sorted().toList()) {
            for (Face face : lines.openFaces(cable)) {
                BlockPos next = cable.next(face);
                Attached attached = devices.get(next);
                if (attached == null) {
                    continue;
                }
                boolean in = attached.in().contains(face.opposite());
                boolean out = attached.out().contains(face.opposite());
                if (in || out) {
                    found.merge(
                            next,
                            new OneWay(attached.device(), in, out),
                            (old, now) -> new OneWay(old.device(), old.in() || now.in(), old.out() || now.out()));
                }
            }
        }
        return found.values().stream()
                .map(way -> way.in() && way.out() ? way.device() : way)
                .toList();
    }

    private final class DevicePorts implements EnergyLines.Ports {

        private final Step step;
        private final List<Device> batteries = new ArrayList<>();

        private DevicePorts(Step step) {
            this.step = step;
        }

        @Override
        public Load load(Line line) {
            List<Device> attached = devicesOf.computeIfAbsent(line, PowerGrid.this::find);
            batteries.clear();
            if (heat) {
                return heat(line, attached);
            }
            List<LineLoad.Battery> states = new ArrayList<>();
            for (Device device : attached) {
                LineLoad.Battery state = device.battery(step);
                if (state != null) {
                    batteries.add(device);
                    states.add(state);
                }
            }
            LineLoad load = new LineLoad(
                    attached.stream().map(Device::demand).toList(),
                    attached.stream().map(Device::offer).toList(),
                    states);
            if (rule == null) {
                return load;
            }
            return (stored, capacity, limit) ->
                    CheckedFlow.of(rule.share(load, stored, capacity, limit), load, stored, capacity, limit);
        }

        private Load heat(Line line, List<Device> attached) {
            HeatLoad load = new HeatLoad(
                    attached.stream()
                            .map(device -> new HeatLoad.Side(device.demand(), device.celsius()))
                            .toList(),
                    attached.stream()
                            .map(device -> new HeatLoad.Side(device.offer(), device.offerCelsius()))
                            .toList());
            return (stored, perDegree, limit) -> {
                HeatLoss loss =
                        HeatLoss.of(stored, perDegree, lines.milliwattsLost(line), step.millis(), lines.lossRest(line));
                lines.lossRest(line, loss.rest());
                return load.plan(stored, perDegree, loss.joules(), limit);
            };
        }

        @Override
        public void apply(Line line, LineFlow flow) {
            List<Device> attached = devicesOf.get(line);
            for (int i = 0; i < attached.size(); i++) {
                attached.get(i).receive(flow.delivered().get(i));
                attached.get(i).take(flow.taken().get(i));
            }
            for (int i = 0; i < batteries.size(); i++) {
                batteries.get(i).change(flow.batteryChanges().get(i));
            }
        }
    }
}
