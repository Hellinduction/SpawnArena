package me.zeronull.spawnarena;

import me.zeronull.spawnarena.commands.impl.*;
import me.zeronull.spawnarena.config.ConfigHandler;
import me.zeronull.spawnarena.events.*;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.logging.Level;

public class SpawnArena extends JavaPlugin {
    public static SpawnArena INSTANCE;
    // Replaced on enable/reload and read from every thread
    public static volatile Arenas arenas;
    public static volatile StatsManager statsManager;
    public static volatile me.zeronull.spawnarena.config.impl.SettingsConfig settings;

    public SpawnArena() {
        INSTANCE = this;
    }

    /** Whether it got far enough starting to have anything to stop (not when WorldGuard or WorldEdit is missing) */
    private boolean started;

    @Override
    public void onEnable() {
        // Arenas are WorldGuard regions, pasted and copied with WorldEdit (or FAWE): without them, say so and stop here
        final org.bukkit.plugin.PluginManager plugins = Bukkit.getPluginManager();
        final boolean worldGuard = plugins.isPluginEnabled("WorldGuard");
        final boolean worldEdit = plugins.isPluginEnabled("WorldEdit") || plugins.isPluginEnabled("FastAsyncWorldEdit");
        if (!worldGuard || !worldEdit) {
            final String missing = !worldGuard && !worldEdit ? "WorldGuard and WorldEdit (or FastAsyncWorldEdit)"
                    : !worldGuard ? "WorldGuard" : "WorldEdit (or FastAsyncWorldEdit)";
            getLogger().severe("SpawnArena needs " + missing + ", which " + (!worldGuard && !worldEdit ? "aren't" : "isn't")
                    + " installed and enabled on this server. Arenas are WorldGuard regions, and are pasted and copied with"
                    + " WorldEdit. Install " + (!worldGuard && !worldEdit ? "them" : "it") + " (a version made for this server:"
                    + " Folia-based servers need a Folia-ready WorldEdit and WorldGuard), then restart. SpawnArena is off until then.");
            plugins.disablePlugin(this);
            return;
        }

        this.started = true;
        settings = ConfigHandler.getInstance().getSettingsConfig();
        Arena.setSpawnWorlds(settings.spawnWorlds);
        Bukkit.getPluginManager().registerEvents(new QueueDistanceListener(), this);
        QueueDistanceListener.startSweep();

        try {
            statsManager = new StatsManager(this, ConfigHandler.getInstance().getDatabaseConfig());
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Failed to initialise database — disabling plugin", e);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        // Saved player names, for leaderboards (off the main thread)
        final StatsManager stats = statsManager;
        Bukkit.getAsyncScheduler().runNow(this, task -> stats.loadNames());

        // Register PlaceholderAPI expansion if PAPI is present
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new SpawnArenaPapiExpansion().register();
        }

        registerEvents();
        registerCommands();
        ProxyBridge.enable();
        FightGlow.cleanUpOnEnable();
        LagOuts.watchOnline();
        MatchSounds.installOnline();
        Threads.globalLater(() -> CoreProtectSkip.install(this), 1L); // (once every plugin is enabled, CoreProtect included)
        // Bets held by fights that never finished (crash/shutdown) go back; a bit later, as the economy
        // plugin may register after this one
        Threads.globalLater(() -> {
            if (Bukkit.getPluginManager().isPluginEnabled("Vault"))
                Bets.refundLeftovers();
        }, 100L);
        if (Bukkit.getPluginManager().isPluginEnabled("voicechat")) {
            try {
                ArenaVoicechat.register();
            } catch (final LinkageError | RuntimeException e) {
                getLogger().warning("Couldn't hook into Simple Voice Chat (" + e + "); separate fights may hear each other.");
            }
        }

        arenas = Arenas.fromList(ConfigHandler.getInstance().registerArenasFromConfig());

        if (!Arena.ArenaUtils.WORLD_EDIT_SUPPORT)
            for (final Arena arena : arenas)
                if (arena.isCrystalPvp())
                    getLogger().warning("Arena " + arena.getArenaName() + " has crystalPvp on, but WorldGuard isn't installed, so it can't be used.");

        // MULTI crystal arenas' copies (their worlds must be there before a crash's leftovers can be undone in them)
        CrystalCopies.startAll();
        CrystalView.start();
        // Undo anything a crash left in crystal arenas, then keep the crash-safety file up to date
        CrystalPvp.restoreLeftovers();
        TopEloSuffix.start();
        CrystalPvp.startSaving();
        // Plugins merged into SpawnArena (11 Nov), each with its own data folder as before: the arena guards
        // (FightTeleportGuard, CrystalFfaLiquids, PearlBlock; each can be turned off in
        // guards.yml) and the stats modules (ArenaWinRate, TournamentWins). On Paper and Folia alike.
        net.bunnymc.arena.guards.ArenaGuards.start(this);
        net.bunnymc.merged.ArenaStatsModules.start(this);
        CanvasWorldChanges.install(); // (last: once all our world-change listeners are there)
    }

    private void registerEvents() {
        if (Arena.ArenaUtils.WORLD_EDIT_SUPPORT)
            Bukkit.getServer().getPluginManager().registerEvents(new ArenaWorldguardPvPEvent(), this);

        Bukkit.getServer().getPluginManager().registerEvents(new ArenaCommandEvent(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new SumoBotListener(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new TeamGuard(), this);
        for (final org.bukkit.entity.Player online : Bukkit.getOnlinePlayers()) // (a reload: they're already on)
            TeamGuard.install(online);
        Bukkit.getServer().getPluginManager().registerEvents(new MatchRecorder(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaReplay.Events(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new FfaFight.GameModeOut(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new BotMenu.Clicks(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new SettingsMenu.Clicks(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new MatchHistoryMenu.Clicks(), this);
        MatchIndex.load();
        Bukkit.getServer().getPluginManager().registerEvents(new BotSkins(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new me.zeronull.spawnarena.events.EgapCooldown(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new me.zeronull.spawnarena.events.FightStatsListener(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new SlapFish(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new SumoShrink(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new SumoIce(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new me.zeronull.spawnarena.events.SnowballKnockback(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new me.zeronull.spawnarena.events.SumoCombo(), this);
        AnticheatExempt.start();
        Arena.ArenaUtils.startKickOutCheck();
        Threads.globalLater(SumoIce::restoreLeftovers, 40L);
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaDropItemEvent(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new me.zeronull.spawnarena.events.ArenaMobSpawnGuard(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new me.zeronull.spawnarena.events.ArenaVillagerGuard(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaPreventCraftingSlot(), this);
        final ArenaPlayerLeave leave = new ArenaPlayerLeave();
        Bukkit.getServer().getPluginManager().registerEvents(leave, this);
        // Before any other plugin hears of a fighter logging out (e.g. one saving their inventory), and again once
        // everything has started up
        ArenaPlayerLeave.runFirst(leave);
        Threads.globalLater(() -> ArenaPlayerLeave.runFirst(leave), 1L);
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaPlayerLeaveAreaEvent(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new QueuePlayerLeave(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new PlayerLeaveSpawn(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaPlayerJoinEvent(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new LiquidListener(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaPlayerInteractEvent(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaPlayerConsumeEvent(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaProjectileDupeFix(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaEntityHideEvent(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaInventoryOpenEvent(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new TeleportKickOut(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaTeamPvPEvent(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaPotionSplashEvent(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaFireFix(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaTeleportGrace(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new DuelRequestListener(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new QueueMenuListener(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new me.zeronull.spawnarena.events.ThrownTridents(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new LagOuts(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new MatchSounds(), this);
        Bukkit.getServer().getPluginManager().registerEvents(new FightGlow(), this);

        if (Bukkit.getPluginManager().isPluginEnabled("FancyHolograms")) {
            LeaderboardHolograms.startReadyEffects();
            Bukkit.getServer().getPluginManager().registerEvents(new LeaderboardHolograms.WorldChange(), this);
        }
        Bukkit.getServer().getPluginManager().registerEvents(new Spleef(), this);
        // Plain Folia fires no teleport events: they're noticed just after and given to SpawnArena's handlers
        Bukkit.getServer().getPluginManager().registerEvents(new me.zeronull.spawnarena.events.FoliaTeleports(), this);
        me.zeronull.spawnarena.events.FoliaTeleports.start();
        if (Arena.ArenaUtils.WORLD_EDIT_SUPPORT) {
            Bukkit.getServer().getPluginManager().registerEvents(new ArenaSpectatorGuard(), this);
            Bukkit.getServer().getPluginManager().registerEvents(new ArenaBoundaryGuard(), this);
            Bukkit.getServer().getPluginManager().registerEvents(new me.zeronull.spawnarena.events.CrystalArenaListener(), this);
            if (CrystalView.supported()) {
                Bukkit.getServer().getPluginManager().registerEvents(new CrystalView(), this);
                Bukkit.getServer().getPluginManager().registerEvents(new WatchMenu.Events(), this);
            }
            // Uses WorldGuard's internal events; if a WorldGuard update changes them, crystal arenas still work
            // (fighters just see WorldGuard's "can't place" messages unless the region allows building)
            try {
                Bukkit.getServer().getPluginManager().registerEvents(new me.zeronull.spawnarena.events.CrystalWorldGuardBypass(), this);
                Bukkit.getServer().getPluginManager().registerEvents(new me.zeronull.spawnarena.events.SpleefWorldGuardBypass(), this);
            } catch (final LinkageError | RuntimeException e) {
                getLogger().warning("Couldn't hook into WorldGuard's events for crystal arenas (" + e
                        + "). Set the build flag to allow in crystal arena regions instead.");
            }
        }
        // Must stay registered after ArenaTeamPvPEvent/ArenaFireFix: same priority runs in registration order
        Bukkit.getServer().getPluginManager().registerEvents(new ArenaDeathEvent(), this);
    }

    private void registerCommands() {
        this.registerCommand("joinarenaqueue", new JoinArenaQueueCommand());
        this.registerCommand("setarenaspawn", new SetArenaSpawnCommand());
        this.registerCommand("createarena", new CreateArenaCommand());
        this.registerCommand("togglearenamode", new ToggleArenaModeCommand());
        this.registerCommand("setupfight", new SetUpFightCommand());
        this.registerCommand("setarenaschematic", new SetArenaSchematicCommand());
        this.registerCommand("setpastelocation", new SetPasteLocationCommand());
        this.registerCommand("restore", new RestoreCommand());
        this.registerCommand("arenastats", new ArenaStatsCommand());
        this.registerCommand("arenaleaderboard", new ArenaLeaderboardCommand());
        this.registerCommand("arenaannounce", new ArenaAnnounceCommand());
        this.registerCommand("arenalock", new ArenaLockCommand());
        this.registerCommand("arenabotfight", new me.zeronull.spawnarena.commands.impl.ArenaBotFightCommand());
        this.registerCommand("arenabotmemory", new me.zeronull.spawnarena.commands.impl.ArenaBotMemoryCommand());
        this.registerCommand("arenabotviewers", (sender, cmd, label, args) -> {
            if (BotPuppet.report(sender) == 0)
                sender.sendMessage("§eNo sumo bots are being drawn right now.");
            return true;
        });
        this.registerCommand("arenareload", new ArenaReloadCommand());
        this.registerCommand("arenapaste", new me.zeronull.spawnarena.commands.impl.ArenaPasteCommand());
        this.registerCommand("arenamove", new ArenaMoveCommand());
        this.registerCommand("setarenaexit", new SetArenaExitCommand());
        this.registerCommand("arenatotems", new me.zeronull.spawnarena.commands.impl.ArenaTotemsCommand());
        this.registerCommand("arenacheck", new me.zeronull.spawnarena.commands.impl.ArenaCheckCommand());
        this.registerCommand("crystalcopies", new me.zeronull.spawnarena.commands.impl.CrystalCopiesCommand());
        this.registerCommand("arenareplay", new me.zeronull.spawnarena.commands.impl.ArenaReplayCommand());
        this.registerCommand("matches", new me.zeronull.spawnarena.commands.impl.MatchesCommand());
        this.registerCommand("arenaduel", new ArenaDuelCommand());
        this.registerCommand("arenawins", new ArenaWinsCommand());
        this.registerCommand("arenasettings", (sender, command, label, args) -> {
            if (sender instanceof org.bukkit.entity.Player player)
                SettingsMenu.open(player);
            else
                sender.sendMessage("You must be a player to run this command!");
            return true;
        });
        this.registerCommand("leavearena", new me.zeronull.spawnarena.commands.impl.LeaveArenaCommand());
        this.registerCommand("arenadrop", new me.zeronull.spawnarena.commands.impl.ArenaDropCommand());
        this.registerCommand("arenabuild", new me.zeronull.spawnarena.commands.impl.ArenaBuildCommand());
        this.registerCommand("arenabet", new me.zeronull.spawnarena.commands.impl.ArenaBetCommand());
        this.registerCommand("arenasetup", new me.zeronull.spawnarena.commands.impl.ArenaSetupCommand());
        this.registerCommand("arenawatch", new WatchMenu.WatchCommand());
        if (Arena.ArenaUtils.WORLD_EDIT_SUPPORT) {
            ArenaWizard.startTimeouts();
            // Undo pastes from arena setups that never finished (the server stopped mid-setup)
            Threads.globalLater(ArenaWizard::restoreLeftovers, 40L);
        }
    }

    private void registerCommand(final String cmdName, final CommandExecutor cmd) {
        final PluginCommand command = super.getCommand(cmdName);

        command.setExecutor(cmd);

        if (cmd instanceof TabCompleter)
            command.setTabCompleter((TabCompleter) cmd);
    }

    @Override
    public void onDisable() {
        if (!this.started)
            return; // (stopped as it started: WorldGuard or WorldEdit missing, nothing of it running)
        net.bunnymc.merged.ArenaStatsModules.stop(this);
        net.bunnymc.arena.guards.ArenaGuards.stop();
        ArenaReplay.stopAll(); // the replays' players taken off everyone watching
        // Its menus close: once reloaded, this copy's menus aren't recognised as its own, so nothing would stop their
        // buttons being taken out
        for (final org.bukkit.entity.Player p : Bukkit.getOnlinePlayers())
            try {
                if (p.getOpenInventory().getTopInventory().getHolder() instanceof QueueMenu
                        || p.getOpenInventory().getTopInventory().getHolder() instanceof WatchMenu
                        || p.getOpenInventory().getTopInventory().getHolder() instanceof BotMenu)
                    p.closeInventory();
                QueueMenu.purge(p);
            } catch (final RuntimeException ignored) {
                // Folia: not this player's thread at shutdown; the purge on join (and the new load's checks) cover it
            }
        // Only when Simple Voice Chat is there: the hook's class can't even load without it
        if (Bukkit.getPluginManager().getPlugin("voicechat") != null) {
            try {
                ArenaVoicechat.unregister();
            } catch (final LinkageError ignored) {
                // its API went away first: nothing of ours left to stop
            }
        }
        CrystalView.stop();
        if (CrystalView.supported())
            WatchMenu.sendEveryoneBack();
        CrystalCopies.undecorateAll();
        this.shutdownArenas();
        BotShow.stop(null);
        SumoBot.removeAll();
        AnticheatExempt.stop();
        me.zeronull.spawnarena.config.ConfigHandler.getInstance().flushPreFights();
        LagOuts.unwatchAll();
        MatchSounds.uninstallAll();
        Threads.finishResults();
        if (statsManager != null) statsManager.close();
    }

    private void shutdownArenas() {
        if (arenas == null || arenas.isEmpty())
            return;

        for (final Arena arena : arenas) {
            new ArrayList<>(arena.allFights()).forEach(fight -> {
                // Including fights still sending players in: some may already have been snapshotted
                if (fight.getState() == FightState.IN_FIGHT || fight.getState() == FightState.PRE_FIGHT_START)
                    fight.endFight();
            });
        }

        CrystalPvp.cleanupAll();
        Arena.ArenaUtils.kickOutLingeringPlayers();
    }
}
