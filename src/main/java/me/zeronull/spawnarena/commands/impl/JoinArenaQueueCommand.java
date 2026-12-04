package me.zeronull.spawnarena.commands.impl;

import me.zeronull.spawnarena.*;
import me.zeronull.spawnarena.commands.ArenaTabComplete;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;

/**
 * /joinarenaqueue <arena>                — joins the 1v1 queue straight away; again to leave (the original NPC command)
 * /joinarenaqueue <arena> <1v1|2v2|auto> — joins that queue straight away; again to leave
 * /joinarenaqueue <arena> menu           — opens the 1v1 / Auto / 2v2 menu
 * Anything but 1v1 (2v2, auto, the menu) needs {@link #MODES_PERMISSION}.
 */
public class JoinArenaQueueCommand extends ArenaTabComplete implements CommandExecutor {
    /** 2v2, auto and the queue menu; without it, players can only queue 1v1. */
    public static final String MODES_PERMISSION = "spawnarena.joinarenaqueue.modes";

    public JoinArenaQueueCommand() {
        super(0);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("You must be a player to run this command!");
            return true;
        }

        // In a countdown: running it again backs out (nobody's stats change; the others are requeued). The menu just
        // opens: only clicking in it backs out
        final me.zeronull.spawnarena.Fight counting = countdownOf(player);
        if (counting != null) {
            if (args.length >= 2 && args[1].equalsIgnoreCase("menu")) {
                final Arena asked = SpawnArena.arenas.of(args[0]);
                QueueMenu.open(player, asked != null && !asked.isFfa() ? asked : counting.getArena());
                return true;
            }
            backOut(player, counting);
            return true;
        }

        if (args.length < 1) {
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&', "&cUsage: /joinarenaqueue <arena> [1v1|2v2|auto|menu|ffa]"));
            return true;
        }

        final Arena arena = SpawnArena.arenas.of(args[0]);
        if (arena == null) {
            sender.sendMessage(ChatColor.RED + "That arena was not found.");
            return true;
        }

        // Free-for-all: straight in, whatever mode was asked for (the setting is checked again, under the
        // arena's lock, when they're let in)
        if (arena.isFfa()) {
            me.zeronull.spawnarena.FfaFight.join(player, arena);
            return true;
        }

        // (a spleef arena's free-for-all is joined like 1v1: by everyone)
        if (args.length >= 2 && !args[1].equalsIgnoreCase("1v1") && !args[1].equalsIgnoreCase("ffa") && !player.hasPermission(MODES_PERMISSION)) {
            sender.sendMessage(ChatColor.RED + "You can only queue 1v1 here: /joinarenaqueue " + arena.getArenaName());
            return true;
        }

        if (args.length >= 2 && args[1].equalsIgnoreCase("menu")) {
            // Already queued here: the menu shows which queue they're in and lets them leave or switch. A fight already
            // running in the arena doesn't stop it opening (they can look, joining from it is still refused)
            final String problem = arena.queue.playerInQueue(player) ? null : cantJoin(player, arena, false, FightMode.ONE_V_ONE);
            if (problem != null) {
                sender.sendMessage(ChatColor.RED + problem);
                return true;
            }
            QueueMenu.open(player, arena);
            return true;
        }

        // Running it again while queued here leaves (auto and no mode leave whichever queue they're in)
        final FightMode current = arena.queue.modeOf(player);
        final boolean anyMode = args.length < 2 || args[1].equalsIgnoreCase("auto");
        if (current != null && (anyMode || current == FightMode.fromLabel(args[1]))) {
            arena.queue.leave(player, "left the queue");
            player.sendMessage(ChatColor.YELLOW + "You've been removed from the queue!");
            return true;
        }

        final FightMode mode = args.length < 2 ? FightMode.ONE_V_ONE
                : args[1].equalsIgnoreCase("auto") ? QueueMenu.autoMode(arena) : FightMode.fromLabel(args[1]);
        if (mode == null) {
            sender.sendMessage(ChatColor.RED + "Unknown mode. Use 1v1, 2v2, auto or menu" + (arena.isSpleef() ? ", or ffa." : "."));
            return true;
        }
        if (mode == FightMode.FREE_FOR_ALL && !arena.isSpleef()) {
            sender.sendMessage(ChatColor.RED + "Only spleef arenas have a free-for-all queue.");
            return true;
        }
        join(player, arena, mode);
        return true;
    }

    /** The fight this player is in the countdown of, or null. */
    public static me.zeronull.spawnarena.Fight countdownOf(final Player player) {
        if (!SpawnArena.arenas.hasFighter(player))
            return null;
        final Arena current = SpawnArena.arenas.of(player);
        final me.zeronull.spawnarena.Fight fight = current == null ? null : current.getFight(player);
        return fight != null && fight.getState() == me.zeronull.spawnarena.FightState.COUNTDOWN ? fight : null;
    }

    /** Backs out of this fight's countdown; false (and told so) if it's too late. */
    public static boolean backOut(final Player player, final me.zeronull.spawnarena.Fight fight) {
        if (fight.cancelBecause(player, player.getName() + " left the queue, so the fight was cancelled.")) {
            player.sendMessage(ChatColor.YELLOW + "You left the queue.");
            return true;
        }
        player.sendMessage(ChatColor.RED + "Too late, the fight is starting!");
        return false;
    }

    /** Why this player can't queue for this arena right now, or null if they can. */
    public static String cantJoin(final Player player, final Arena arena) {
        return cantJoin(player, arena, true, FightMode.ONE_V_ONE);
    }

    /**
     * As {@link #cantJoin(Player, Arena)} for this mode's queue. While a SINGLE arena has a fight running, the next match's
     * players (2 for 1v1, 4 for 2v2) can already queue: it starts once the fight is over and the arena reset. {@code busy}
     * false leaves that check out.
     */
    private static String cantJoin(final Player player, final Arena arena, final boolean busy, final FightMode mode) {
        if (!SpawnArena.settings.arenasOpen)
            return "The arenas are closed right now. Try again later!";
        if (arena.isLocked())
            return "That arena is closed right now. Try again later!";
        if (!arena.isSetUp())
            return "That arena has not been fully setup!";
        if (SpawnArena.arenas.isInQueue(player, arena.queue))
            return "You are already queued for another arena.";
        if (SpawnArena.arenas.hasFighter(player))
            return "You are already in a fight!";
        if (!Arena.isSpawnWorld(player.getWorld()))
            return "You must be at spawn to use this command!";
        if (player.getGameMode() == org.bukkit.GameMode.SPECTATOR)
            return "You can't join while in spectator mode.";
        if (SpawnArena.settings.queueMaxDistance > 0 && arena.distanceFrom(player.getLocation()) > SpawnArena.settings.queueMaxDistance)
            return "You are too far from that arena!";
        if (mode == FightMode.FREE_FOR_ALL) {
            if (busy && !arena.queue.playerInQueue(player) && arena.queue.size(mode) >= ArenaQueue.ffaMaxPlayers())
                return "The next free-for-all round is full. Wait for it to start, then join!";
        } else if (busy && !arena.queue.playerInQueue(player) && running(arena) && arena.queue.size(mode) >= mode.players())
            return "There's a fight in that arena and the next match is full. Wait for it to finish, then join!";
        return null;
    }

    /** Validates and joins (or switches to) the given mode's queue. A free-for-all arena is joined straight away. */
    public static void join(final Player player, final Arena arena, final FightMode mode) {
        if (arena.isFfa()) {
            me.zeronull.spawnarena.FfaFight.join(player, arena);
            return;
        }
        if (arena.queue.modeOf(player) == mode) {
            player.sendMessage(ChatColor.YELLOW + "You're already in the " + arena.getArenaName() + " " + mode.label()
                    + " queue. Run /joinarenaqueue " + arena.getArenaName() + " to leave.");
            return;
        }
        final String problem = cantJoin(player, arena, true, mode);
        if (problem != null) {
            player.sendMessage(ChatColor.RED + problem);
            return;
        }
        addToQueue(arena, player, mode);
    }

    public static void addToQueue(final Arena arena, final Player player) {
        addToQueue(arena, player, FightMode.ONE_V_ONE);
    }

    public static void addToQueue(final Arena arena, final Player player, final FightMode mode) {
        // Checked against the arena under its lock: it can't become a free-for-all between the checks and this
        synchronized (arena) {
            if (arena.isFfa()) {
                player.sendMessage(ChatColor.RED + "That arena just became a free-for-all. Run /joinarenaqueue " + arena.getArenaName() + " again to go in.");
                return;
            }
            me.zeronull.spawnarena.DuelManager.cancelSentRequests(player, "joined a queue");
            arena.queue.addPlayerToQueue(player, mode);
        }

        // Joining can immediately start a match, which takes players back out of the queue
        if (arena.queue.playerInQueue(player)) {
            final int waiting = arena.queue.size(mode);
            final int left = arena.queue.ffaSecondsLeft();
            final String message = mode == FightMode.FREE_FOR_ALL
                    ? String.format("&aYou've joined the &e%s free-for-all&a! &7(%d waiting, including you; %s)", arena.getArenaName(), waiting,
                        left >= 0 ? "it starts in " + left + "s" : "it starts once 2 are in")
                    : mode == FightMode.ONE_V_ONE
                    ? (waiting <= 1
                        ? String.format("&aYou've joined the &e%s 1v1&a queue! &7Waiting for an opponent...", arena.getArenaName())
                        : String.format("&aYou've joined the &e%s 1v1&a queue! &7(%d players waiting, including you)", arena.getArenaName(), waiting))
                    : String.format("&aYou've joined the &e%s 2v2&a queue! &7(%d/%d players)", arena.getArenaName(), waiting, mode.players());
            player.sendMessage(ChatColor.translateAlternateColorCodes('&', message));
            if (running(arena))
                player.sendMessage(ChatColor.translateAlternateColorCodes('&', "&7A fight is on in that arena: your match starts once it's over. Stay near the arena (/joinarenaqueue "
                        + arena.getArenaName() + " again to leave)."));
        } else {
            player.sendMessage(ChatColor.translateAlternateColorCodes('&', "&aYou've joined the queue! &7Match found, get ready!"));
        }
        // (clicked: their arena settings, where it can be turned off)
        if (me.zeronull.spawnarena.SettingsMenu.wantsQueueWarning(player))
            player.sendMessage(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacyAmpersand().deserialize(
                    "&eWarning! If you have issues (e.g. you lost your inventory or need it restored for another reason), &c&l&ndo NOT&e rejoin the arena. Tell staff, warn other players, and avoid dying an excessive number of times. Otherwise, your inventory logs will be lost! &7[Settings]")
                    .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(net.kyori.adventure.text.Component.text("Click for your arena settings (turn this warning off there)",
                            net.kyori.adventure.text.format.NamedTextColor.GRAY)))
                    .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/arenasettings")));
    }

    /** A SINGLE arena with a fight going on (the next match waits for it). */
    private static boolean running(final Arena arena) {
        return arena.getArenaMode() == ArenaMode.SINGLE && !arena.getFights().isEmpty();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 2)
            return (sender.hasPermission(MODES_PERMISSION) ? List.of("1v1", "2v2", "auto", "menu") : List.of("1v1")).stream().filter(s -> s.startsWith(args[1].toLowerCase())).toList();
        if (args.length > 2)
            return Collections.emptyList();
        return super.onTabComplete(sender, command, label, args);
    }
}
