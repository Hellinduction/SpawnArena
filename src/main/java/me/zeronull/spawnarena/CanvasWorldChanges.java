package me.zeronull.spawnarena;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventException;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.RegisteredListener;

/**
 * Canvas (a Folia fork) never fires {@link PlayerChangedWorldEvent}, and respawns through events of its own: everything
 * of ours that tidies up when someone changes world (glow teams, bots and crystal views drawn by packets, holograms,
 * a replay they were watching) would never run there. On Canvas this fires it to our own listeners after Canvas's
 * teleports, portals and respawns into another world, and redraws bots after a respawn.
 */
final class CanvasWorldChanges implements Listener {
    private static final String EVENTS = "io.canvasmc.canvas.event.";
    private static boolean installed;
    /** Player -> their world before a respawn */
    private final Map<UUID, World> before = new ConcurrentHashMap<>();

    private CanvasWorldChanges() {
    }

    /** Once our listeners are all registered. Nothing off Canvas. */
    static void install() {
        if (installed)
            return;
        try {
            Class.forName(EVENTS + "EntityPostTeleportAsyncEvent");
        } catch (final ClassNotFoundException notCanvas) {
            return;
        }
        installed = true;
        final CanvasWorldChanges bridge = new CanvasWorldChanges();
        SpawnArena.INSTANCE.getServer().getPluginManager().registerEvents(bridge, SpawnArena.INSTANCE);
        bridge.on("EntityPostTeleportAsyncEvent", e -> {
            if (get(e, "getEntity") instanceof Player player && get(e, "getFrom") instanceof Location from)
                bridge.changed(player, from.getWorld());
        });
        bridge.on("EntityPostPortalAsyncEvent", e -> {
            if (get(e, "getEntity") instanceof Player player && get(e, "getFrom") instanceof World from)
                bridge.changed(player, from);
        });
        bridge.on("PlayerRespawnAsyncEvent", e -> {
            if (get(e, "getPlayer") instanceof Player player)
                bridge.before.put(player.getUniqueId(), player.getWorld());
        });
        bridge.on("PlayerPostRespawnAsyncEvent", e -> {
            if (get(e, "getPlayer") instanceof Player player) {
                bridge.changed(player, bridge.before.remove(player.getUniqueId()));
                BotPuppet.redraw(player); // (as SumoBotListener does on a respawn, which Canvas doesn't fire)
            }
        });
        SpawnArena.INSTANCE.getLogger().info("Canvas: world changes passed on to SpawnArena's own listeners.");
    }

    @EventHandler
    public void onQuit(final PlayerQuitEvent e) {
        this.before.remove(e.getPlayer().getUniqueId());
    }

    private void changed(final Player player, final World from) {
        if (from == null || from.getUID().equals(player.getWorld().getUID()))
            return;
        final PlayerChangedWorldEvent event = new PlayerChangedWorldEvent(player, from);
        for (final RegisteredListener listener : PlayerChangedWorldEvent.getHandlerList().getRegisteredListeners()) {
            if (listener.getPlugin() != SpawnArena.INSTANCE)
                continue;
            try {
                listener.callEvent(event);
            } catch (final EventException | RuntimeException e) {
                SpawnArena.INSTANCE.getLogger().warning("Tidying up after " + player.getName() + " changed world: " + e);
            }
        }
    }

    private void on(final String name, final Consumer<Event> action) {
        try {
            final Class<? extends Event> type = Class.forName(EVENTS + name).asSubclass(Event.class);
            SpawnArena.INSTANCE.getServer().getPluginManager().registerEvent(type, this, EventPriority.MONITOR,
                    (listener, event) -> {
                        if (type.isInstance(event))
                            action.accept(event);
                    }, SpawnArena.INSTANCE, true);
        } catch (final ClassNotFoundException missing) {
            SpawnArena.INSTANCE.getLogger().warning("This Canvas has no " + name + ": world changes from it aren't noticed.");
        }
    }

    private static Object get(final Event event, final String getter) {
        try {
            final Method m = event.getClass().getMethod(getter);
            return m.invoke(event);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
