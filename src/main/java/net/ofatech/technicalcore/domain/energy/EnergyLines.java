package net.ofatech.technicalcore.domain.energy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.line.Line;
import net.ofatech.technicalcore.domain.line.Lines;

/**
 * The lines of one grid that carry electricity or heat. The cables of a line share one store; {@link #share} says which
 * part of it a cable saves. Not thread safe: use it on the world thread.
 */
public final class EnergyLines {

    /** Connects a line to the machines on it. */
    public interface Ports {

        /** Reads what is attached. An error here pauses the line before anything moved. */
        Load load(Line line);

        /** Writes the result to the same machines, in the same order. It must not fail or change any line. */
        void apply(Line line, LineFlow flow);
    }

    private static final class Cell {
        private final Cable cable;
        private long share;

        private Cell(Cable cable, long share) {
            this.cable = cable;
            this.share = share;
        }
    }

    private static final class Store {
        private long stored;
        /** Millionths of a joule the line still has to lose to the air. */
        private long lossRest;
        /** Whether the shares of the cables add up to {@link #stored}. */
        private boolean settled = true;
        /** Position order. Null after the line changed, with the numbers below out of date. */
        private List<Cell> cells;

        private long capacity;
        private long watts;
        private long milliwattsLost;
        private BlockPos weakest;
        private boolean atLimit;
        private Throwable pausedBy;

        private void changed() {
            cells = null;
            pausedBy = null;
        }
    }

    private final Lines lines = new Lines();
    private final Map<BlockPos, Cell> cells = new HashMap<>();
    private final Map<Line, Store> stores = new LinkedHashMap<>();
    private long version;

    private final boolean heat;

    public EnergyLines() {
        this(false);
    }

    /** @param heat whether the lines carry heat, which evens out in a line and goes into the air with a broken pipe */
    public EnergyLines(boolean heat) {
        this.heat = heat;
    }

    /** Adds a placed or loaded cable with the energy it saved. It joins its neighbours at the next update. */
    public void add(BlockPos pos, Cable cable, Set<Face> openFaces, long share) {
        if (share < 0) {
            throw new DomainException("A cable cannot hold " + share + " joules");
        }
        lines.add(pos, openFaces);
        version++;
        cells.put(pos, new Cell(cable, share));
    }

    public void setFaces(BlockPos pos, Set<Face> openFaces) {
        Store store = stores.get(lines.lineAt(pos));
        if (store != null) {
            settle(lines.lineAt(pos), store);
        }
        lines.setFaces(pos, openFaces);
        version++;
    }

    /** @return the energy the cable takes with it */
    public long unload(BlockPos pos) {
        Line line = lines.lineAt(pos);
        if (line != null) {
            settle(line, stores.get(line));
        }
        lines.remove(pos);
        version++;
        Cell cell = cells.remove(pos);
        if (line != null) {
            Store store = stores.get(line);
            store.stored -= cell.share;
            store.changed();
            if (line.members().isEmpty()) {
                stores.remove(line);
            }
        }
        return cell.share;
    }

    /**
     * Removes a broken cable and gives its energy to the cables it touched. The heat of a broken pipe goes into the air,
     * so that the others do not get hotter than any source made them.
     *
     * @return the energy lost, which for electricity is zero unless it touched no other cable
     */
    public long breakCable(BlockPos pos) {
        List<BlockPos> neighbours = lines.connected(pos);
        long share = unload(pos);
        if (heat || neighbours.isEmpty()) {
            return share;
        }
        long[] equal = new long[neighbours.size()];
        Arrays.fill(equal, 1);
        long[] parts = Shares.split(share, equal);
        for (int i = 0; i < parts.length; i++) {
            BlockPos next = neighbours.get(i);
            cells.get(next).share += parts[i];
            Store store = stores.get(lines.lineAt(next));
            if (store != null) {
                store.stored += parts[i];
            }
        }
        return 0;
    }

    /** @return the energy this cable has to save */
    public long share(BlockPos pos) {
        Line line = lines.lineAt(pos);
        if (line != null) {
            settle(line, stores.get(line));
        }
        return cells.get(pos).share;
    }

    /** @return the cable's line, or null if there is no cable or it was added after the last update */
    public Line lineAt(BlockPos pos) {
        return lines.lineAt(pos);
    }

    /** @return the faces of this cable that can connect */
    public Set<Face> openFaces(BlockPos pos) {
        return lines.openFaces(pos);
    }

    /** @return a number that changes whenever a cable is added, removed or turned */
    long version() {
        return version;
    }

    /** What hangs on the lines changed. */
    void touch() {
        version++;
    }

    public List<Line> all() {
        return List.copyOf(stores.keySet());
    }

    public LineStatus status(Line line) {
        Store store = stores.get(line);
        refresh(line, store);
        return new LineStatus(store.stored, store.capacity, store.watts, store.weakest, store.atLimit, store.pausedBy);
    }

    /** @return what the line loses to the air for each degree */
    long milliwattsLost(Line line) {
        Store store = stores.get(line);
        refresh(line, store);
        return store.milliwattsLost;
    }

    long lossRest(Line line) {
        return stores.get(line).lossRest;
    }

    void lossRest(Line line, long millionths) {
        stores.get(line).lossRest = millionths;
    }

    /** @return all energy in the cables of this grid, including cables added after the last update */
    public long total() {
        long total = 0;
        for (Store store : stores.values()) {
            total += store.stored;
        }
        for (Map.Entry<BlockPos, Cell> entry : cells.entrySet()) {
            if (lines.lineAt(entry.getKey()) == null) {
                total += entry.getValue().share;
            }
        }
        return total;
    }

    /** Joins and cuts lines after cables were added, removed or turned. */
    public void update() {
        lines.update(new Lines.Changes() {
            @Override
            public void created(Line line) {
                Store store = new Store();
                store.stored = sharesOf(line);
                stores.put(line, store);
            }

            @Override
            public void split(Line from, Line piece) {
                Store rest = stores.get(from);
                Store store = new Store();
                store.stored = sharesOf(piece);
                rest.stored -= store.stored;
                rest.changed();
                stores.put(piece, store);
            }

            @Override
            public void joined(Line into, Line gone) {
                Store store = stores.get(into);
                Store other = stores.remove(gone);
                store.stored += other.stored;
                store.lossRest += other.lossRest;
                store.settled &= other.settled && !heat;
                store.changed();
            }
        });
    }

    /**
     * Moves the energy of one step. A line whose machines fail is paused alone; the others go on.
     *
     * @return the lines that were paused in this step
     */
    public List<Line> step(Step step, Ports ports) {
        update();
        List<Line> paused = new ArrayList<>();
        for (Line line : all()) {
            Store store = stores.get(line);
            // Gone when an addon's rule took the line out while another was asked.
            if (store == null || store.pausedBy != null) {
                continue;
            }
            try {
                refresh(line, store);
                long asked = version;
                LineFlow flow = ports.load(line).plan(store.stored, store.capacity, step.joules(store.watts));
                if (version != asked) {
                    // The answer is for what is no longer there, so nothing of it is carried out.
                    throw new DomainException("Its rule changed blocks while it was asked");
                }
                store.settled &= flow.stored() == store.stored;
                store.stored = flow.stored();
                store.atLimit = flow.atLimit();
                ports.apply(line, flow);
            } catch (RuntimeException | LinkageError e) {
                store.pausedBy = e;
                if (!line.members().isEmpty()) {
                    paused.add(line);
                }
            }
        }
        return paused;
    }

    public void resume(Line line) {
        stores.get(line).pausedBy = null;
    }

    private long sharesOf(Line line) {
        long sum = 0;
        for (BlockPos pos : line.members()) {
            sum += cells.get(pos).share;
        }
        return sum;
    }

    private void refresh(Line line, Store store) {
        if (store.cells != null) {
            return;
        }
        List<BlockPos> order = line.members().stream().sorted().toList();
        store.cells = order.stream().map(cells::get).toList();
        store.capacity = 0;
        store.watts = Long.MAX_VALUE;
        store.milliwattsLost = 0;
        for (int i = 0; i < order.size(); i++) {
            Cable cable = store.cells.get(i).cable;
            store.capacity += cable.capacity();
            store.milliwattsLost += cable.milliwattsLost();
            if (cable.watts() < store.watts) {
                store.watts = cable.watts();
                store.weakest = order.get(i);
            }
        }
    }

    private void settle(Line line, Store store) {
        if (store.settled) {
            return;
        }
        refresh(line, store);
        long[] parts = Shares.split(
                store.stored,
                store.cells.stream().mapToLong(cell -> cell.cable.capacity()).toArray());
        for (int i = 0; i < parts.length; i++) {
            store.cells.get(i).share = parts[i];
        }
        store.settled = true;
    }
}
