package net.ofatech.technicalcore.probe;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;

/** Saved data of every probe block: a cable's share, a battery's charge or a generator's burn time. */
public final class ProbeBlock implements Component<ChunkStore> {

    static final BuilderCodec<ProbeBlock> CODEC = BuilderCodec.builder(ProbeBlock.class, ProbeBlock::new)
            .append(new KeyedCodec<>("Energy", Codec.LONG), (b, v) -> b.energy = v, b -> b.energy)
            .add()
            .append(new KeyedCodec<>("BurnMillis", Codec.LONG), (b, v) -> b.burnMillis = v, b -> b.burnMillis)
            .add()
            .append(new KeyedCodec<>("UnloadMark", Codec.LONG), (b, v) -> b.unloadMark = v, b -> b.unloadMark)
            .add()
            .append(new KeyedCodec<>("StopMark", Codec.LONG), (b, v) -> b.stopMark = v, b -> b.stopMark)
            .add()
            .build();

    static ComponentType<ChunkStore, ProbeBlock> type;

    long energy;
    long burnMillis;
    long unloadMark;
    long stopMark;
    transient boolean unloadWritten;

    @Override
    public Component<ChunkStore> clone() {
        var copy = new ProbeBlock();
        copy.copyFrom(this);
        return copy;
    }

    void copyFrom(ProbeBlock other) {
        energy = other.energy;
        burnMillis = other.burnMillis;
        unloadMark = other.unloadMark;
        stopMark = other.stopMark;
    }

    void add(ProbeBlock other) {
        energy += other.energy;
        burnMillis += other.burnMillis;
        unloadMark += other.unloadMark;
        stopMark += other.stopMark;
    }

    @Override
    public String toString() {
        return "energy=" + energy + " burnMillis=" + burnMillis + " unloadMark=" + unloadMark + " stopMark=" + stopMark;
    }
}
