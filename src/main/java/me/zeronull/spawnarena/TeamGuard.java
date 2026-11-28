package me.zeronull.spawnarena;

import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/**
 * Keeps every client's teams in a state its game accepts. Fight colours put a fighter on a team of ours, sent to the
 * clients only; their game then has them off whatever team they were on (a rank team, BunnyCore's {@code r999member}...).
 * The server doesn't know, and if it then says "take them off that team", the game disconnects ("Player is either on
 * another team or not on any team"). So each player's connection notes which team their game has everyone on, from
 * every team packet it's sent (ours and every plugin's), and takes out of a packet anyone it would take off a team their
 * game doesn't have them on. When a colour comes off, {@link #rejoinRealTeam} puts the fighter back on the team each
 * viewer's own scoreboard has them on, as a join (which can't fail), never as a remove and re-add.
 */
final class TeamGuard implements Listener {
    private static final String NAME = "spawnarena_teams";
    private static final int ADD = 0, REMOVE = 1, JOIN = 3, LEAVE = 4;

    private static boolean broken;
    private static Class<?> packetClass;
    private static Field method, name, players, parameters;
    private static Constructor<?> rebuild;
    private static Constructor<?> newScoreboard, newTeam;
    private static Method playerPacket;
    private static Object joinAction;

    private static synchronized boolean ready() {
        if (packetClass != null)
            return true;
        if (broken)
            return false;
        try {
            final ClassLoader cl = Bukkit.getServer().getClass().getClassLoader();
            final Class<?> packet = Class.forName("net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket", true, cl);
            final Class<?> action = Class.forName("net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket$Action", true, cl);
            final Class<?> scoreboard = Class.forName("net.minecraft.world.scores.Scoreboard", true, cl);
            final Class<?> playerTeam = Class.forName("net.minecraft.world.scores.PlayerTeam", true, cl);
            method = BotPuppet.field(packet, "method");
            name = BotPuppet.field(packet, "name");
            players = BotPuppet.field(packet, "players");
            parameters = BotPuppet.field(packet, "parameters");
            rebuild = packet.getDeclaredConstructor(String.class, int.class, Optional.class, Collection.class);
            rebuild.setAccessible(true);
            newScoreboard = scoreboard.getConstructor();
            newTeam = playerTeam.getConstructor(scoreboard, String.class);
            playerPacket = packet.getMethod("createPlayerPacket", playerTeam, String.class, action);
            joinAction = action.getField("ADD").get(null);
            packetClass = packet;
            return true;
        } catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
            broken = true;
            SpawnArena.INSTANCE.getLogger().warning("Couldn't guard players' teams (" + e + "): a team change from another plugin during a"
                    + " fight may disconnect someone.");
            return false;
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(final PlayerJoinEvent e) {
        install(e.getPlayer());
    }

    static void install(final Player player) {
        if (!ready())
            return;
        try {
            final Channel channel = LagOuts.channelOf(player);
            channel.eventLoop().execute(() -> {
                if (channel.pipeline().get(NAME) == null && channel.pipeline().get("packet_handler") != null)
                    channel.pipeline().addBefore("packet_handler", NAME, new Guard());
            });
        } catch (final ReflectiveOperationException | RuntimeException e) {
            // (no connection to watch, e.g. a fake player)
        }
    }

    /** On a player's connection: their game's teams, and team packets it couldn't take out. */
    private static final class Guard extends ChannelDuplexHandler {
        /** Entry -> the team their game has it on ("" for none, known); entries never seen aren't here */
        private final Map<String, String> teamOf = new HashMap<>();

        @Override
        public void write(final ChannelHandlerContext ctx, final Object msg, final ChannelPromise promise) throws Exception {
            if (packetClass.isInstance(msg)) {
                final Object out;
                try {
                    out = this.check(msg);
                } catch (final ReflectiveOperationException | RuntimeException e) {
                    super.write(ctx, msg, promise);
                    return;
                }
                if (out == null) {
                    promise.setSuccess(); // nothing in it their game could take
                    return;
                }
                super.write(ctx, out, promise);
                return;
            }
            super.write(ctx, msg, promise);
        }

        /** The packet as their game can take it (null: none of it), noting what it changes. */
        @SuppressWarnings("unchecked")
        private Object check(final Object packet) throws ReflectiveOperationException {
            final int how = method.getInt(packet);
            final String team = (String) name.get(packet);
            final Collection<String> entries = (Collection<String>) players.get(packet);
            switch (how) {
                case ADD, JOIN -> {
                    if (entries == null || entries.isEmpty())
                        return packet;
                    // Someone in a fight colour: not moved onto another team meanwhile (they'd lose the colour); they're
                    // put back on their own when it comes off (rejoinRealTeam)
                    final List<String> kept = new ArrayList<>(entries.size());
                    for (final String entry : entries) {
                        final String on = this.teamOf.get(entry);
                        if (on != null && fightColour(on) && !fightColour(team))
                            continue;
                        kept.add(entry);
                        this.teamOf.put(entry, team);
                    }
                    if (kept.size() == entries.size())
                        return packet;
                    if (kept.isEmpty() && how == JOIN)
                        return null;
                    return rebuild.newInstance(team, how, parameters.get(packet), kept); // (a new team is still made)
                }
                case REMOVE -> this.teamOf.replaceAll((entry, on) -> on.equals(team) ? "" : on);
                case LEAVE -> {
                    if (entries == null || entries.isEmpty())
                        return packet;
                    final List<String> kept = new ArrayList<>(entries.size());
                    for (final String entry : entries) {
                        final String on = this.teamOf.get(entry);
                        if (on != null && !on.equals(team))
                            continue; // their game has them on another team, or none: it would disconnect them
                        kept.add(entry);
                        this.teamOf.put(entry, "");
                    }
                    if (kept.size() == entries.size())
                        return packet;
                    if (kept.isEmpty())
                        return null;
                    return rebuild.newInstance(team, LEAVE, Optional.empty(), kept);
                }
                default -> {
                }
            }
            return packet;
        }
    }

    /** One of our fight colour teams (FightGlow's, SideTeams'), as opposed to bots' or anyone else's. */
    private static boolean fightColour(final String team) {
        return team.startsWith("sa_glow_") || team.startsWith("sa_side_");
    }

    /**
     * A fight colour taken off {@code fighter}: back on the team each viewer's own scoreboard has them on (their rank team,
     * say), sent as a join, to that viewer alone. Their game had them off it for the fight.
     */
    static void rejoinRealTeam(final Player fighter) {
        if (!ready())
            return;
        final String entry = fighter.getName();
        for (final Player viewer : Bukkit.getOnlinePlayers()) {
            try {
                final Scoreboard board = viewer.getScoreboard();
                final Team real = board == null ? null : board.getEntryTeam(entry);
                if (real == null)
                    continue;
                final Object team = newTeam.newInstance(newScoreboard.newInstance(), real.getName());
                BotPuppet.send(viewer, playerPacket.invoke(null, team, entry, joinAction));
            } catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
                // (that viewer's left, or their scoreboard can't be read here)
            }
        }
    }
}
