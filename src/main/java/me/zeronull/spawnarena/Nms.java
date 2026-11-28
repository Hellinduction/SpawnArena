package me.zeronull.spawnarena;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Optional;
import org.bukkit.Bukkit;
import org.bukkit.UnsafeValues;

/**
 * What changed in the server's own code between 1.21.11 and 26.3 (Canvas, Paper), for the parts drawn by packets (bots,
 * replays, crystal arena views, fight glow teams). Each works on both: whichever the running server has.
 * <ul>
 *   <li>team colours: {@code PlayerTeam.setColor(ChatFormatting)} became {@code setColor(Optional<TeamColor>)};</li>
 *   <li>entity types moved from {@code EntityType} to {@code EntityTypes};</li>
 *   <li>the position sync packet takes a {@code PositionPath} and the rotation instead of a {@code PositionMoveRotation};</li>
 *   <li>arm swings left the animate packet for a packet of their own;</li>
 *   <li>a new entity id is asked for by world.</li>
 * </ul>
 */
final class Nms {
    private Nms() {
    }

    private static ClassLoader loader() {
        return Bukkit.getServer().getClass().getClassLoader();
    }

    // ── Entity types ──

    /** The server's entity type by its field name (END_CRYSTAL, PLAYER...). */
    static Object entityType(final String name) throws ReflectiveOperationException {
        try {
            return Class.forName("net.minecraft.world.entity.EntityType", true, loader()).getField(name).get(null);
        } catch (final NoSuchFieldException moved) {
            return Class.forName("net.minecraft.world.entity.EntityTypes", true, loader()).getField(name).get(null); // 26.3
        }
    }

    // ── Team colours ──

    private static Method setColor;
    private static boolean optional;
    private static Class<?> colourType;

    /**
     * Gives a packet team (a server {@code PlayerTeam}) a colour: {@code name} as Adventure and the server name colours
     * ("red", "light_purple"...); null or "reset" for none.
     */
    static void teamColour(final Object team, final String name) throws ReflectiveOperationException {
        if (setColor == null || !setColor.getDeclaringClass().isInstance(team))
            findSetColor(team.getClass());
        final String upper = name == null ? "RESET" : name.toUpperCase(Locale.ROOT);
        if (optional) {
            Object colour = null;
            if (!upper.equals("RESET"))
                try {
                    colour = colourType.getField(upper).get(null);
                } catch (final NoSuchFieldException unknown) {
                    // (not a colour: none)
                }
            setColor.invoke(team, Optional.ofNullable(colour));
            return;
        }
        final Object colour;
        try {
            colour = colourType.getField(upper).get(null);
        } catch (final NoSuchFieldException unknown) {
            return;
        }
        setColor.invoke(team, colour);
    }

    private static void findSetColor(final Class<?> playerTeam) throws ReflectiveOperationException {
        try {
            colourType = Class.forName("net.minecraft.ChatFormatting", true, playerTeam.getClassLoader());
            setColor = playerTeam.getMethod("setColor", colourType);
            optional = false;
        } catch (final NoSuchMethodException newer) {
            colourType = Class.forName("net.minecraft.world.scores.TeamColor", true, playerTeam.getClassLoader()); // 26.3
            setColor = playerTeam.getMethod("setColor", Optional.class);
            optional = true;
        }
    }

    // ── Position sync ──

    private static Constructor<?> sync;
    private static boolean syncPath;
    private static Method pathOf, position, yRot, xRot;

    /** A packet moving entity {@code id} to {@code moveRotation} (a server {@code PositionMoveRotation}). */
    static Object sync(final int id, final Object moveRotation, final boolean onGround) throws ReflectiveOperationException {
        if (sync == null) {
            final ClassLoader cl = loader();
            final Class<?> packet = Class.forName("net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket", true, cl);
            final Class<?> pmr = Class.forName("net.minecraft.world.entity.PositionMoveRotation", true, cl);
            position = pmr.getMethod("position");
            yRot = pmr.getMethod("yRot");
            xRot = pmr.getMethod("xRot");
            try {
                sync = packet.getConstructor(int.class, pmr, boolean.class);
                syncPath = false;
            } catch (final NoSuchMethodException newer) { // 26.3
                final Class<?> path = Class.forName("net.minecraft.world.entity.PositionPath", true, cl);
                pathOf = path.getMethod("of", Class.forName("net.minecraft.world.phys.Vec3", true, cl));
                sync = packet.getConstructor(int.class, path, float.class, float.class, boolean.class);
                syncPath = true;
            }
        }
        if (!syncPath)
            return sync.newInstance(id, moveRotation, onGround);
        return sync.newInstance(id, pathOf.invoke(null, position.invoke(moveRotation)), yRot.invoke(moveRotation), xRot.invoke(moveRotation), onGround);
    }

    // ── Arm swings ──

    private static Constructor<?> animate, swingPacket;
    private static Field animateId;
    private static Object mainHand, offHand, swingDefault;
    private static boolean swingLooked;

    /** Entity {@code id} swinging an arm; {@code nmsEntity} is any server entity (the animate packet is made from one). */
    static Object swing(final int id, final boolean off, final Object nmsEntity) throws ReflectiveOperationException {
        if (!swingLooked) {
            final ClassLoader cl = loader();
            try { // 26.3
                final Class<?> hand = Class.forName("net.minecraft.world.InteractionHand", true, cl);
                final Class<?> animation = Class.forName("net.minecraft.world.item.component.SwingAnimation", true, cl);
                swingPacket = Class.forName("net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket", true, cl)
                        .getConstructor(int.class, hand, animation);
                mainHand = hand.getField("MAIN_HAND").get(null);
                offHand = hand.getField("OFF_HAND").get(null);
                swingDefault = animation.getField("DEFAULT").get(null);
            } catch (final ClassNotFoundException older) {
                final Class<?> packet = Class.forName("net.minecraft.network.protocol.game.ClientboundAnimatePacket", true, cl);
                animate = packet.getConstructor(Class.forName("net.minecraft.world.entity.Entity", true, cl), int.class);
                animateId = packet.getDeclaredField("id");
                animateId.setAccessible(true);
            }
            swingLooked = true;
        }
        if (swingPacket != null)
            return swingPacket.newInstance(id, off ? offHand : mainHand, swingDefault);
        final Object packet = animate.newInstance(nmsEntity, off ? 3 : 0); // SWING_OFF_HAND / SWING_MAIN_HAND
        animateId.setInt(packet, id);
        return packet;
    }

    // ── Removed entity ids ──

    /** {@code ClientboundRemoveEntitiesPacket}'s ids: {@code getEntityIds()}, {@code entityIds()} on 26.3. */
    static Method removedIds(final Class<?> removePacket) throws NoSuchMethodException {
        try {
            return removePacket.getMethod("getEntityIds");
        } catch (final NoSuchMethodException newer) {
            return removePacket.getMethod("entityIds");
        }
    }

    // ── Entity ids ──

    private static Method nextId, nextIdInWorld;
    private static boolean idLooked;

    /** A fresh entity id, for something only drawn by packets. */
    @SuppressWarnings("deprecation")
    static int nextEntityId() {
        final UnsafeValues unsafe = Bukkit.getUnsafe();
        try {
            if (!idLooked) {
                try {
                    nextId = UnsafeValues.class.getMethod("nextEntityId");
                } catch (final NoSuchMethodException newer) {
                    nextIdInWorld = UnsafeValues.class.getMethod("nextEntityId", org.bukkit.World.class); // 26.3
                }
                idLooked = true;
            }
            if (nextId != null)
                return (int) nextId.invoke(unsafe);
            return (int) nextIdInWorld.invoke(unsafe, Bukkit.getWorlds().get(0));
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException("Couldn't get an entity id from the server", e);
        }
    }
}
