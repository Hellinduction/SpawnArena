package me.zeronull.spawnarena.config.impl;

import de.exlll.configlib.Comment;
import de.exlll.configlib.Configuration;
import de.exlll.configlib.YamlConfigurationProperties;

@Configuration
public final class SettingsConfig {

    public static final YamlConfigurationProperties PROPERTIES = YamlConfigurationProperties.newBuilder().build();

    @Comment({"Worlds that count as spawn: players must be in one to create arenas, toggle arena modes, join queues and duel.",
            "Arenas can be in any of them. Empty = every world counts (e.g. spawnWorlds: [\"world\"] to keep it to one)."})
    public java.util.List<String> spawnWorlds = new java.util.ArrayList<>();

    @Comment({"How far (in blocks) a queued player can walk from their arena's WorldGuard region before",
            "being removed from the queue. Also cancels a fight that's still counting down. 0 disables it."})
    public double queueMaxDistance = 64;

    @Comment({"Players this close to an arena (in its world, in blocks) see its match results in chat even with /arenawins off.",
            "0 = /arenawins off hides them everywhere."})
    public int winsNearbyDistance = 64;

    @Comment({"Broadcast fight results to the whole server. When false, only the winner and loser see them.",
            "Toggle in game with /arenaannounce"})
    public boolean broadcastWins = true;

    @Comment({"Whether players can join arenas and new fights can start. Fights already running always finish.",
            "Toggle in game with /arenalock (e.g. close before reloading the plugin)"})
    public volatile boolean arenasOpen = true;

    @Comment({"Arenas closed on their own, by name, whatever arenasOpen says. Fights already running there always finish.",
            "Toggle in game with /arenalock <arena>"})
    public volatile java.util.List<String> lockedArenas = new java.util.ArrayList<>();

    @Comment({"Record sumo, spleef and crystal matches between players (spleef free-for-all rounds too), tick by tick",
            "(positions, looks, keys held, swings and hits; spleef and crystal: blocks broken and placed; crystal: crystals,",
            "totems, health and gear), to plugins/SpawnArena/recordings/, for replays",
            "(/matches), /arenacheck, and one day training a bot on how real players play. About 1-3 KB a match."})
    public boolean recordSumoMatches = true;

    @Comment({"Record fighters' Simple Voice Chat talk (proximity voice, never groups) with their matches, to hear in the replay",
            "(to the one watching it, from where each spoke). Off by default. When on, everyone in a recorded match is told at",
            "its start that their voice is being recorded (privacy law wants people told); when off, nothing is said or kept."})
    public boolean recordVoice = false;

    @Comment({"Fighters in a MULTI crystal arena's copy see the players watching from the real arena (as figures where they",
            "stand). Off by default: the copy shows only the match itself."})
    public boolean showWatchersInCopies = false;

    @Comment("Most space the recordings take, in MB: past it, the oldest go. 0 = no limit.")
    public long recordingMaxMb = 2048;

    @Comment({"Currency symbol for short reward amounts like \"$5k\". Leave empty to copy it from the",
            "economy plugin's own formatting (falls back to \"$\" if there's no economy)."})
    public String currencySymbol = "";

    @Comment({"Most money one player can earn from arena win rewards per day (server time), across all arenas.",
            "0 = no limit."})
    public double dailyRewardCap = 1_500_000;

    @Comment({"Payouts in a row against the same opponent. After that many, beating them again doesn't pay",
            "until the player beats someone else (paid or not). 0 = no limit."})
    public int sameOpponentLimit = 3;

    @Comment({"Rated fights a player needs in an arena before they show on its Elo leaderboard (their \"You\" line says",
            "unranked until then), so winning a couple and never playing again can't top it. 0 = everyone shows."})
    public int eloMinGames = 5;

    @Comment({"W/L (wins / losses) leaderboards only list players with at least this many games in that arena, so someone",
            "who's 1-0 can't top them. 0 = everyone shows."})
    public int ratioMinGames = 20;

    @Comment({"K/D (free-for-all kills / deaths) leaderboards only list players with at least this many free-for-all kills in",
            "that arena, so a few lucky kills and quitting can't top them. The board's #1 also gets the #1 tag (topEloSuffix),",
            "as free-for-alls have no Elo."})
    public int kdMinKills = 50;

    @Comment({"Don't pay win rewards when the winner and loser have ever connected from the same IP address.",
            "IPs are stored hashed. Local/LAN addresses are ignored."})
    public boolean blockSameIpRewards = true;

    @Comment({"Don't count fights between players who have ever connected from the same IP address (alts)",
            "towards wins, win streaks or the leaderboards."})
    public boolean blockSameIpStats = true;

    @Comment({"Seconds of \"Starting in...\" after players are paired, before the fight starts. They can still back out",
            "during it. 0 = straight in."})
    public int countdownSeconds = 3;

    @Comment("Losing a win streak at least this long gets a dramatic announcement. 0 disables it.")
    public int streakEndAnnounceThreshold = 5;

    @Comment({"Every counted match in an arena is numbered (its result message says which: \"(match #3,969)\"). A match whose number",
            "is a multiple of one of these pays its winner(s) that much, on top of their win reward and not counted toward",
            "dailyRewardCap. The biggest that fits pays: with 100 and 1000, the 1,000th, 2,000th... pay the 1000 one and the 100th,",
            "200th, 1,100th... the 100 one. Each arena counts its own matches. Empty = no milestone rewards."})
    public java.util.Map<Integer, Double> milestoneRewards = new java.util.LinkedHashMap<>(java.util.Map.of(100, 50_000.0, 1000, 250_000.0));

    @Comment({"A milestone match over in less than this many seconds passes its milestone on to the next match that isn't, so",
            "it can't be grabbed by throwing a quick one. 0 = any length."})
    public int milestoneMinSeconds = 15;

    @Comment("How close (in blocks) to an arena's region you must be to shift-right-click someone for a duel there")
    public double duelRadius = 10;

    @Comment("Seconds before an unanswered duel request expires")
    public int duelRequestSeconds = 60;

    @Comment({"With the SpawnArena bridge plugin on your Velocity proxy, win announcements go to every server on the",
            "network. Without the bridge (or with this off), they're announced in this server's chat as usual."})
    public boolean proxyBroadcast = true;

    @Comment({"Most a player can bet with /arenabet. One bet at a time, only for their next fight: it's cancelled if that",
            "fight can't pay out (their win reward there isn't ready) or is a duel. 0 turns betting off."})
    public double betMax = 75000;

    @Comment({"What winning a bet pays on top of getting it back, as a percentage of the bet (50 = bet 50k, win 25k extra).",
            "Losing loses the bet. The bonus counts toward dailyRewardCap."})
    public int betWinBonusPercent = 50;

    @Comment({"If the arena's tick rate (TPS) averaged below this during a fight, the loser gets lagRefundPercent of their",
            "bet back (not if they quit). On Folia it's the tick rate of the part of the world the arena is in. 0 turns it off."})
    public double lagRefundBelowTps = 17;

    @Comment("How much of a lost bet comes back after a laggy fight (see lagRefundBelowTps), as a percentage")
    public int lagRefundPercent = 50;

    @Comment({"A fighter whose connection drops mid-fight (the server times them out, or they send nothing for",
            "lagOutQuietSeconds and then disconnect) doesn't lose: a 1v1 ends as a draw with no stats changed and bets",
            "given back; in 2v2 they're out but get their bet back. At most this many per player per day, after which",
            "it counts as quitting. 0 turns it off."})
    public int lagOutsPerDay = 2;

    @Comment("How long a fighter must have sent nothing before disconnecting for it to count as a lag-out")
    public double lagOutQuietSeconds = 3;

    @Comment({"Outline everyone in a running fight with a glow in that fight's own colour, so spectators can tell",
            "matches apart. Fighters see it too (it shows through walls)."})
    public boolean fightGlow = true;

    @Comment({"With fightGlow: fighters see their own side green and the other side red (name and outline), sent only to",
            "them; everyone else sees the fight's colour. Their name tag keeps its rank prefix. false = everyone sees",
            "the fight's colour."})
    public boolean fightGlowSides = true;

    @Comment({"CoreProtect logs nothing inside crystal arenas (CrystalPvP, CrystalFFA, and each copy of a MULTI one): the",
            "blocks and crystals placed and blown up there are put back by the arena itself. false = logged as anywhere else."})
    public boolean coreProtectSkipsCrystalArenas = true;

    @Comment({"Free-for-all arenas: seconds after hitting or being hit by another player that someone counts as in combat.",
            "They can't /leavearena until it runs out, logging out or teleporting away in combat counts as dying, and",
            "everyone who hit a player in this window gets the kill."})
    public int ffaCombatSeconds = 10;

    @Comment({"Free-for-all arenas: seconds a player can't be hurt after joining, so they can't be killed as they appear.",
            "Ends early if they attack someone. 0 turns it off."})
    public int ffaSpawnProtectionSeconds = 3;

    @Comment({"Free-for-all arenas: a kill streak of every this many kills (5, 10, 15...) is announced to the server,",
            "and so is someone ending a streak at least this long. 0 keeps every free-for-all message inside the arena."})
    public int ffaStreakAnnounce = 5;

    @Comment({"Random sumo's Ice Rink in MULTI arenas (several matches on the same platform): the ice is only shown to that",
            "match's players (the real floor doesn't change). Their game slides on it while the server still sees the old floor,",
            "which some anticheats may flag. Set to false and Ice Rink is never picked in MULTI arenas (SINGLE arenas use real ice)."})
    public boolean sumoIceInMulti = true;

    @Comment({"Crystal and spleef arenas in MULTI mode: how many matches can run at once. Each is fought in a full copy of the arena in a",
            "world of its own (spawnarena_<arena>_<n>), made with the Spawn world's settings. On plain Folia, which can't make",
            "worlds while running, they're made through the Worlds plugin, or must be made beforehand (/crystalcopies)."})
    public int crystalMultiMatches = 3;

    @Comment({"How far around a MULTI crystal or spleef arena's region is copied for its matches (walls, deck, dome), in blocks each way.",
            "Not used when there's a WorldGuard region called <arena>_copy (e.g. crystal_copy): then exactly that is copied."})
    public int crystalCopyMargin = 32;

    @Comment({"MULTI crystal arenas' copy worlds are added to your combat logger's list of worlds it leaves alone when they're",
            "made: the YAML file (from the server folder) and the list in it (keys joined with dots), then this console",
            "command reloads it. Only missing names are added, at the end of the list; a copy of the file is kept first.",
            "Empty file = off."})
    public String combatLoggerWorldsFile = "plugins/Economy/config.yml";
    public String combatLoggerWorldsSection = "COMBAT-MANAGER.EXCLUDED-WORLDS";
    public String combatLoggerWorldsReload = "economy reload";

    @Comment({"MULTI crystal and spleef arenas: players on spawn see every match at once in the real arena (fighters as mannequins, blocks",
            "changed in any match, the newest change winning). Around each fighter their own match's blocks always show:",
            "this many blocks out to the sides..."})
    public int crystalViewBubbleRadius = 3;

    @Comment("...this many below their feet...")
    public int crystalViewBubbleBelow = 2;

    @Comment("...and this many above their head.")
    public int crystalViewBubbleAbove = 2;

    @Comment("How far from a MULTI crystal or spleef arena players on spawn see its matches, in blocks")
    public int crystalViewDistance = 96;

    @Comment({"Crystal arenas: blocks fighters can dig out of the arena's own floor during a fight (put back afterwards, like",
            "everything else). Only below the spawns' feet and under the open pit (never under a wall), and only inside",
            "the arena's region. Bedrock is never diggable, even if listed. Empty list = nothing of the floor can be dug."})
    public java.util.List<String> crystalDiggableBlocks = new java.util.ArrayList<>(java.util.List.of(
            "dirt", "grass_block", "coarse_dirt", "rooted_dirt", "podzol", "mud", "sand", "gravel", "netherrack", "obsidian", "stone",
            "coal_ore", "copper_ore", "iron_ore", "lapis_ore", "gold_ore", "redstone_ore", "diamond_ore", "emerald_ore"));

    @Comment({"Crystal arenas in free-for-all: the arena is put back as it was every this many minutes while people are in",
            "it (with a 10 second warning; anyone the floor comes back around is moved up to where they fit). 0 = only when",
            "everyone has left."})
    public int crystalFfaResetMinutes = 5;

    @Comment({"MULTI Ice Rink and Moon Gravity players aren't flagged by the anticheat for their match (it flags the sliding,",
            "as it sees the real floor, and the moon jumps), whichever is installed (found by itself):",
            "Vulcan: only its movement checks are turned off for them; combat and the rest keep working.",
            "bunnyAC: they're taken out of it altogether for the match and put back as soon as they're out (staff-exempted",
            "players are left alone). bunnyAC must let the console run its admin commands (security:",
            "require-authenticated-admin: false), or it refuses and nobody is exempted."})
    public boolean iceRinkAnticheatExempt = true;

    @Comment({"With LuckPerms: each arena's #1 on its Elo board (a free-for-all's: K/D) gets this suffix (%arena% is the arena's name). Someone #1 in",
            "several arenas shows the one they got to first. Empty turns it off (and takes the suffixes off again).",
            "Colours are whatever your chat plugin reads in a LuckPerms suffix: &6 codes, or hex like &#FFD700."})
    public String topEloSuffix = " &#FFD700#1 &#FFA62B%arena%";

    @Comment({"Also give the tag as a LuckPerms suffix (true), or only as the %spawnarena_top_elo% placeholder (false), to put",
            "where you want it (e.g. TAB's tagsuffix/tabsuffix). A suffix gets picked up by every plugin that shows suffixes."})
    public boolean topEloLuckPermsSuffix = false;

    @Comment("LuckPerms priority of that suffix: high, so it shows over any suffix a rank or other plugin gives")
    public int topEloSuffixPriority = 1000;

    @Comment({"A free-for-all (crystal, sumo, any arena) is recorded (recordSumoMatches) in parts of this many seconds, each with everyone in",
            "at the time (a part also ends when the arena's put back, and when everyone's gone). 30 at least."})
    public int crystalFfaRecordingSeconds = 180;

    @Comment({"How often (seconds) anyone who isn't fighting is looked for inside an arena with a fight on (a free-for-all too) and sent",
            "to its exit: a safety net on top of the guards that stop them walking or teleporting in. 0 = off."})
    public int kickOutCheckSeconds = 1;

    @Comment({"Spleef arenas' free-for-all queue (/joinarenaqueue <arena> ffa): once 2 are waiting, how many seconds more",
            "players get to join before the round starts with everyone waiting (straight away once it's full)."})
    public int spleefFfaWaitSeconds = 15;

    @Comment("Most players in one spleef free-for-all round (the rest wait for the next).")
    public int spleefFfaMaxPlayers = 16;

    @Comment({"Folia only: whether this server fires teleport and respawn events (plain Folia fires none; Canvas and forks of it,",
            "like Vex, do). false: SpawnArena notices teleports itself, just after they happen (from what the server sends the",
            "player), and treats them as it treats a teleport event, moving the player back if it would have stopped it. It also",
            "notices by itself when this server does fire them, and then uses them. true: it relies on the events alone."})
    public boolean foliaPatchedTeleportEvent = false;

    @Comment({"Commands fighters can still use mid-fight (all others are blocked): messaging, and staff punishing someone",
            "(players without the permission just get the usual \"no permission\"). Each one's aliases are allowed too (e.g. msg",
            "also lets through tell, w and whisper if the plugin that owns it registers them)."})
    public java.util.List<String> fightAllowedCommands = new java.util.ArrayList<>(java.util.List.of(
            "msg", "tell", "whisper", "w", "m", "t", "pm", "dm", "message", "r", "reply", "ignore", "unignore",
            "msgtoggle", "togglemsg",
            "kick", "ban", "tempban", "ipban", "banip", "tempipban", "mute", "tempmute", "ipmute", "tempipmute",
            "warn", "unban", "unmute", "unwarn", "history", "checkban", "checkmute", "checkwarn", "alts", "report", "helpop"));
}
