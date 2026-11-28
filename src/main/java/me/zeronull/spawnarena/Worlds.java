package me.zeronull.spawnarena;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;

/**
 * Worlds by the names our files use, on servers that name them by key (26.3, e.g. a world loaded by a world plugin as
 * {@code minecraft:bunnyspawn} where settings say {@code BunnySpawn}). A name not found as it is is tried as a key
 * ({@code world} as {@code minecraft:overworld}, {@code BunnySpawn} as {@code minecraft:bunnyspawn}), and a world found
 * by a name is called by that name from then on, so what we save reads as what we were given.
 */
public final class Worlds {
    private static final Map<String, String> VANILLA = Map.of("world", "minecraft:overworld", "world_nether", "minecraft:the_nether",
            "world_the_end", "minecraft:the_end");
    /** World key -> the name our files call it */
    private static final Map<String, String> NAMES = new ConcurrentHashMap<>();

    private Worlds() {
    }

    /** The world our files call {@code name}, or null. */
    public static World get(final String name) {
        if (name == null || name.isEmpty())
            return null;
        World world = Bukkit.getWorld(name);
        if (world == null) {
            final String lower = name.toLowerCase(Locale.ROOT);
            final NamespacedKey key = NamespacedKey.fromString(VANILLA.getOrDefault(lower, lower.contains(":") ? lower : "minecraft:" + lower));
            world = key == null ? null : Bukkit.getWorld(key);
        }
        if (world != null && !name.contains(":"))
            NAMES.putIfAbsent(world.getKey().toString(), name);
        return world;
    }

    /** What our files call {@code world}: the name it was found by, else its own name (never its key, for a vanilla one). */
    public static String name(final World world) {
        final String known = NAMES.get(world.getKey().toString());
        if (known != null)
            return known;
        final String own = world.getName();
        if (own != null && !own.isEmpty() && !own.contains(":"))
            return own;
        final String key = world.getKey().toString();
        for (final Map.Entry<String, String> e : VANILLA.entrySet())
            if (e.getValue().equals(key))
                return e.getKey();
        return world.getKey().getNamespace().equals(NamespacedKey.MINECRAFT) ? world.getKey().getKey() : key;
    }
}
