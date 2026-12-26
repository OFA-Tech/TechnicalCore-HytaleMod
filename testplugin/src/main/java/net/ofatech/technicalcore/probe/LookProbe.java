package net.ofatech.technicalcore.probe;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.system.tick.TickingSystem;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.entity.nameplate.Nameplate;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.TargetUtil;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nonnull;
import org.joml.Vector3d;
import org.joml.Vector3i;

/** TC-202, test T8: a HUD line with what the server's look ray hits, and one nameplate over a block. */
final class LookProbe {

    private static final String HUD = "TCProbeLook";
    private static final int REACH = 32;

    // The players who switched the line on, with the line each was last sent.
    private static final Map<UUID, String> SENT = new ConcurrentHashMap<>();

    private static volatile Ref<EntityStore> label;

    private LookProbe() {}

    /** Returns whether the line is on now. */
    static boolean toggle(UUID player) {
        if (SENT.remove(player) != null) {
            return false;
        }
        SENT.put(player, "");
        return true;
    }

    static boolean on(UUID player) {
        return SENT.containsKey(player);
    }

    static void forget(UUID player) {
        SENT.remove(player);
    }

    static String line(String block, Vector3i at) {
        return at == null
                ? "Ray: nothing within " + REACH + " blocks"
                : "Ray: " + block + " at " + at.x + " " + at.y + " " + at.z;
    }

    private static final class Hud extends CustomUIHud {
        Hud(PlayerRef player) {
            super(player, HUD);
        }

        @Override
        protected void build(@Nonnull UICommandBuilder commands) {
            commands.appendInline(
                    null,
                    "Group { Anchor: (Left: 20, Top: 60, Width: 700, Height: 32); Label #TCProbeLook {"
                            + " Style: (FontSize: 18, TextColor: #ffffff, RenderBold: true); } }");
        }

        void say(String line) {
            var commands = new UICommandBuilder();
            commands.set("#TCProbeLook.Text", line);
            update(false, commands);
        }
    }

    private static String look(World world, Ref<EntityStore> ref) {
        var at = TargetUtil.getTargetBlock(ref, REACH, world.getEntityStore().getStore());
        var cell = at == null ? null : WaterCommands.Cell.at(world, at);
        return cell == null
                ? line(null, null)
                : line(BlockType.getAssetMap()
                        .getAsset(cell.blocks().get(at.x, at.y, at.z))
                        .getId(), at);
    }

    private static void refresh(World world) {
        for (var player : world.getPlayerRefs()) {
            var last = SENT.get(player.getUuid());
            var ref = player.getReference();
            if (last == null || ref == null || !ref.isValid()) {
                continue;
            }
            var now = look(world, ref);
            if (!now.equals(last)) {
                var hud = world.getEntityStore()
                        .getStore()
                        .getComponent(ref, Player.getComponentType())
                        .getHudManager()
                        .getCustomHud(HUD);
                if (hud instanceof Hud mine) {
                    mine.say(now);
                    SENT.replace(player.getUuid(), now);
                }
            }
        }
    }

    static final class Toggle extends AbstractPlayerCommand {
        Toggle() {
            super("look", "Switch the HUD line with what the server's look ray hits");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context,
                @Nonnull Store<EntityStore> store,
                @Nonnull Ref<EntityStore> ref,
                @Nonnull PlayerRef player,
                @Nonnull World world) {
            var huds = store.getComponent(ref, Player.getComponentType()).getHudManager();
            boolean on = toggle(player.getUuid());
            if (on) {
                huds.addCustomHud(player, new Hud(player));
            } else {
                huds.removeCustomHud(player, HUD);
            }
            ShipCommands.say(context, "Look line " + (on ? "on" : "off"));
        }
    }

    static final class Label extends AbstractPlayerCommand {
        Label() {
            super("label", "Put a nameplate over the block you look at, or take it away");
        }

        @Override
        protected void execute(
                @Nonnull CommandContext context,
                @Nonnull Store<EntityStore> store,
                @Nonnull Ref<EntityStore> ref,
                @Nonnull PlayerRef player,
                @Nonnull World world) {
            var old = label;
            label = null;
            if (old != null && old.isValid()) {
                // The label may be in another world than the player.
                var its = old.getStore();
                its.getExternalData().getWorld().execute(() -> {
                    if (old.isValid()) {
                        its.removeEntity(old, RemoveReason.REMOVE);
                    }
                });
                ShipCommands.say(context, "Label removed");
                return;
            }
            var at = TargetUtil.getTargetBlock(ref, REACH, store);
            if (at == null) {
                ShipCommands.say(context, "Look at a block first");
                return;
            }
            var holder = EntityStore.REGISTRY.newHolder();
            var transform = new TransformComponent();
            transform.setPosition(new Vector3d(at.x + 0.5, at.y + 1.2, at.z + 0.5));
            holder.addComponent(TransformComponent.getComponentType(), transform);
            holder.addComponent(UUIDComponent.getComponentType(), new UUIDComponent(UUID.randomUUID()));
            holder.addComponent(NetworkId.getComponentType(), new NetworkId(store.getExternalData().takeNextNetworkId()));
            holder.addComponent(Nameplate.getComponentType(), new Nameplate("TCProbe label"));
            holder.ensureComponent(EntityModule.get().getVisibleComponentType());
            holder.ensureComponent(EntityStore.REGISTRY.getNonSerializedComponentType());
            world.execute(() -> label = world.getEntityStore().getStore().addEntity(holder, AddReason.SPAWN));
            ShipCommands.say(context, "Label placed over " + at.x + " " + at.y + " " + at.z);
        }
    }

    /** Four times a second; a line is sent only when it changes. */
    static final class Watching extends TickingSystem<EntityStore> {
        private final Map<String, Float> waited = new ConcurrentHashMap<>();

        @Override
        public void tick(float dt, int systemIndex, @Nonnull Store<EntityStore> store) {
            var world = store.getExternalData().getWorld();
            if (waited.merge(world.getName(), dt, Float::sum) < 0.25f) {
                return;
            }
            waited.put(world.getName(), 0f);
            var shown = label;
            Vector3d at = shown != null && shown.isValid() && shown.getStore() == store
                    ? new Vector3d(store.getComponent(shown, TransformComponent.getComponentType())
                            .getPosition())
                    : null;
            // Not inside this tick: reading or waking a section may add entities to the store being ticked.
            world.execute(() -> {
                refresh(world);
                if (at != null) {
                    ShipCommands.Sailing.keepTicking(world, at.x, at.y, at.z);
                }
            });
        }
    }
}
