package top.mcocet.orcak;

import org.bukkit.plugin.java.JavaPlugin;
import top.mcocet.orcak.command.*;
import top.mcocet.orcak.command.OrcakCommand.OrcakCommand;
import top.mcocet.orcak.gui.GuiListener;
import top.mcocet.orcak.gui.OrcakGuiManager;
import top.mcocet.orcak.listener.*;
import top.mcocet.orcak.util.*;
import top.mcocet.orcak.util.PlayerStats;

public final class Orcak extends JavaPlugin {

    private ConfigManager configManager;
    private DatabaseManager databaseManager;
    private volatile boolean isGlobalMuted = false;
    private BannedItemsManager bannedItemsManager;
    private OrcakGuiManager guiManager;
    private TempBanManager tempBanManager;
    private ScoreboardManager scoreboardManager;
    private FlyCommand flyCommand;
    private OrcakCommand orcakCommand;
    private CommandLimitListener commandLimitListener;
    private ItemLimitListener itemLimitListener;
    private ChunkEntityLimitListener chunkEntityLimitListener;
    private ChunkItemLimitListener chunkItemLimitListener;
    private CustomHelpCommand customHelpCommand;
    private VanishManager vanishManager;


    // 存储被锁定位置的玩家及其锁定位置
    private final java.util.Map<java.util.UUID, org.bukkit.Location> lockedPositions = new java.util.concurrent.ConcurrentHashMap<>();

    // 存储被锁定游戏模式的玩家及其锁定模式
    private final java.util.Map<java.util.UUID, org.bukkit.GameMode> lockedGameModes = new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        // 初始化配置管理器
        configManager = new ConfigManager(this);

        // 创建help.txt文件（如果不存在）
        configManager.createHelpFile();

        // 初始化隐身状态管理器
        vanishManager = new VanishManager(this);

        // 初始化临时封禁投票管理器
        tempBanManager = new TempBanManager(this);

        // 初始化违禁物品管理器
        bannedItemsManager = new BannedItemsManager(this);

        // 注册help命令监听器
        getServer().getPluginManager().registerEvents(new HelpCommandExecutor(this, configManager), this);

        // 初始化数据库管理器
        databaseManager = new DatabaseManager(this);

        // 注册玩家数据监听器
        getServer().getPluginManager().registerEvents(new PlayerDataListener(this, databaseManager), this);

        // 注册命令执行限制监听器
        commandLimitListener = new CommandLimitListener(this, configManager);
        getServer().getPluginManager().registerEvents(commandLimitListener, this);

        // 注册聊天颜色监听器
        getServer().getPluginManager().registerEvents(new ChatColorListener(this, databaseManager), this);

        // 注册区块实体限制监听器
        chunkEntityLimitListener = new ChunkEntityLimitListener(this, configManager);
        getServer().getPluginManager().registerEvents(chunkEntityLimitListener, this);

        // 注册聊天频率限制监听器
        getServer().getPluginManager().registerEvents(new ChatRateLimitListener(this, configManager, databaseManager), this);

        // 注册区块凋落物限制监听器
        chunkItemLimitListener = new ChunkItemLimitListener(this, configManager);
        getServer().getPluginManager().registerEvents(chunkItemLimitListener, this);

        // 注册玩家伤害限制监听器
        getServer().getPluginManager().registerEvents(new DamageLimitListener(this, configManager), this);

        // 注册攻击频率限制监听器
        getServer().getPluginManager().registerEvents(new AttackRateLimitListener(this, configManager), this);

        // 注册药水效果限制监听器
        getServer().getPluginManager().registerEvents(new PotionLimitListener(this, configManager), this);

        // 注册死亡消息监听器
        getServer().getPluginManager().registerEvents(new DeathMessageListener(this, configManager), this);

        // 注册游戏模式锁定监听器
        getServer().getPluginManager().registerEvents(new GameModeLockListener(this), this);

        // 注册位置锁定监听器
        getServer().getPluginManager().registerEvents(new PositionLockListener(this), this);

        // 注册IP限制监听器
        getServer().getPluginManager().registerEvents(new IPLimitListener(this, configManager, databaseManager), this);

        // 注册踢人次数限制监听器
        getServer().getPluginManager().registerEvents(new KickLimitListener(this, configManager), this);

        // 注册违禁物品监听器
        getServer().getPluginManager().registerEvents(new BannedItemListener(this, configManager, bannedItemsManager), this);

        // 注册物品数量限制监听器
        itemLimitListener = new ItemLimitListener(this, configManager);
        getServer().getPluginManager().registerEvents(itemLimitListener, this);

        // 初始化自定义帮助命令处理器
        customHelpCommand = new CustomHelpCommand(this, configManager);

        // 注册命令拦截监听器
        getServer().getPluginManager().registerEvents(new HelpCommandListener(customHelpCommand), this);

        // 注册stat命令执行器和补全器
        StatCommandExecutor statExecutor = new StatCommandExecutor(this, databaseManager);
        getCommand("stat").setExecutor(statExecutor);
        getCommand("stat").setTabCompleter(statExecutor);

        // 注册orcak母命令执行器和补全器
        orcakCommand = new OrcakCommand(this, databaseManager, tempBanManager);
        getCommand("orcak").setExecutor(orcakCommand);
        getCommand("orcak").setTabCompleter(orcakCommand);

        // 注册临时封禁投票命令；是否可使用由配置在运行时动态判断
        TempBanCommand tempBanExecutor = new TempBanCommand(this, tempBanManager);
        getCommand("tdban").setExecutor(tempBanExecutor);
        getCommand("tdban").setTabCompleter(tempBanExecutor);

        // 注册跟随清理监听器
        getServer().getPluginManager().registerEvents(new FollowCleanupListener(orcakCommand), this);

        // 注册chatcolor命令执行器和补全器
        ChatColorCommand chatColorExecutor = new ChatColorCommand(this, databaseManager);
        getCommand("chatcolor").setExecutor(chatColorExecutor);
        getCommand("chatcolor").setTabCompleter(chatColorExecutor);

        // 注册自杀命令执行器
        SuicideCommand suicideExecutor = new SuicideCommand(this);
        getCommand("514").setExecutor(suicideExecutor);
        getCommand("k").setExecutor(suicideExecutor);

        // 注册飞行命令执行器和清理监听器
        flyCommand = new FlyCommand(this);
        getCommand("fly").setExecutor(flyCommand);
        getServer().getPluginManager().registerEvents(flyCommand, this);

        // 注册title命令执行器和补全器
        TitleCommand titleExecutor = new TitleCommand(this, databaseManager);
        getCommand("ctitle").setExecutor(titleExecutor);
        getCommand("ctitle").setTabCompleter(titleExecutor);

        // 初始化GUI管理器
        guiManager = new OrcakGuiManager(this, databaseManager);

        // 注册GUI事件监听器
        getServer().getPluginManager().registerEvents(new GuiListener(), this);

        // 初始化计分板管理器；enable 开关由管理器在启动和重载时动态判断
        scoreboardManager = new ScoreboardManager(this);
        scoreboardManager.startUpdater();
        getServer().getPluginManager().registerEvents(new ScoreboardJoinListener(this), this);

        // 注册背包/末影箱界面监听（命令入口为 /orcak invsee、/orcak ec）
        getServer().getPluginManager().registerEvents(new ContainerViewListener(this), this);

        // 注册隐身相关事件监听（命令入口为 /orcak vanish）
        getServer().getPluginManager().registerEvents(new VanishListener(this), this);

        // 从数据库加载位置锁定信息
        loadPositionLocks();
        loadGameModeLocks();

        getLogger().info("Orcak插件已启用！");
    }

    @Override
    public void onDisable() {
        // 清理所有跟随任务
        // 注意：需要在获取命令执行器之前保存引用，或者在 OrcakCommand 中提供静态清理方法
        // 这里简化处理，直接依赖任务自动清理

        // 保存配置
        if (configManager != null) {
            configManager.saveConfig();
        }

        // 清理临时封禁投票管理器
        if (tempBanManager != null) {
            tempBanManager.cleanup();
        }

        // 清理计分板管理器
        if (scoreboardManager != null) {
            scoreboardManager.cleanup();
        }

        // 清理飞行命令状态和定时任务
        if (flyCommand != null) {
            flyCommand.cleanup();
        }

        // 清理跟随、Ground 任务及临时位置锁
        if (orcakCommand != null) {
            orcakCommand.cleanupAll();
        }

        // 关闭数据库连接
        if (databaseManager != null) {
            databaseManager.close();
        }

        getLogger().info("Orcak插件已禁用！");
    }

    /**
     * 获取配置管理器实例
     */
    public ConfigManager getConfigManager() {
        return configManager;
    }

    /**
     * 重载可热更新的配置和缓存。
     */
    public void reloadPluginConfiguration() {
        reloadConfig();
        configManager.reloadConfig();

        if (commandLimitListener != null) {
            commandLimitListener.reloadMonitoredCommands();
        }
        if (itemLimitListener != null) {
            itemLimitListener.reloadLimits();
        }
        if (chunkEntityLimitListener != null) {
            chunkEntityLimitListener.restartCheckTask();
        }
        if (chunkItemLimitListener != null) {
            chunkItemLimitListener.restartCheckTask();
        }
        if (customHelpCommand != null) {
            customHelpCommand.reloadConfig();
        }
        if (flyCommand != null) {
            flyCommand.onConfigReload();
        }
        if (scoreboardManager != null) {
            scoreboardManager.reload();
        }
    }

    /**
     * 检查是否为 Folia 环境
     */
    public boolean isFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /**
     * 获取全局禁言状态
     */
    public boolean isGlobalMuted() {
        return isGlobalMuted;
    }

    /**
     * 设置全局禁言状态
     */
    public void setGlobalMuted(boolean globalMuted) {
        isGlobalMuted = globalMuted;
    }

    /**
     * 锁定玩家的位置
     */
    public void lockPlayerPosition(org.bukkit.entity.Player player, org.bukkit.Location location) {
        lockedPositions.put(player.getUniqueId(), location);

        // 更新数据库中的位置锁定信息
        PlayerStats stats = databaseManager.getPlayerStats(player.getUniqueId());
        if (stats == null) {
            stats = databaseManager.loadPlayerStats(player.getUniqueId(), player.getName());
        }
        if (stats != null) {
            stats.setPosLocked(true);
            stats.setLockedWorld(location.getWorld().getName());
            stats.setLockedX(location.getX());
            stats.setLockedY(location.getY());
            stats.setLockedZ(location.getZ());
            databaseManager.savePlayerStats(stats);
        }
    }

    /**
     * 解锁玩家的位置
     */
    public void unlockPlayerPosition(org.bukkit.entity.Player player) {
        unlockPlayerPosition(player.getUniqueId(), player.getName());
    }

    /**
     * 按 UUID 解锁位置，玩家离线时也能清理数据库状态。
     */
    public void unlockPlayerPosition(java.util.UUID playerId, String playerName) {
        lockedPositions.remove(playerId);

        PlayerStats stats = databaseManager.getPlayerStats(playerId);
        if (stats == null && playerName != null) {
            stats = databaseManager.loadPlayerStats(playerId, playerName);
        }
        if (stats != null) {
            stats.setPosLocked(false);
            stats.setLockedWorld("");
            stats.setLockedX(0.0);
            stats.setLockedY(0.0);
            stats.setLockedZ(0.0);
            databaseManager.savePlayerStats(stats);
        }
    }

    /**
     * 检查玩家位置是否被锁定
     */
    public boolean isPlayerPositionLocked(org.bukkit.entity.Player player) {
        // 首先检查内存中的锁定状态
        if (lockedPositions.containsKey(player.getUniqueId())) {
            return true;
        }

        // 然后检查数据库中的锁定状态
        PlayerStats stats = databaseManager.getPlayerStats(player.getUniqueId());
        return stats != null && stats.isPosLocked();
    }

    /**
     * 获取玩家的锁定位置
     */
    public org.bukkit.Location getLockedPosition(org.bukkit.entity.Player player) {
        // 首先检查内存中的位置
        org.bukkit.Location memoryLocation = lockedPositions.get(player.getUniqueId());
        if (memoryLocation != null && memoryLocation.getWorld() != null
            && org.bukkit.Bukkit.getWorld(memoryLocation.getWorld().getName()) != null) {
            return memoryLocation;
        }
        if (memoryLocation != null) {
            lockedPositions.remove(player.getUniqueId());
        }

        // 然后从数据库加载位置
        PlayerStats stats = databaseManager.getPlayerStats(player.getUniqueId());
        if (stats != null && stats.isPosLocked()) {
            org.bukkit.World world = org.bukkit.Bukkit.getWorld(stats.getLockedWorld());
            if (world != null) {
                return new org.bukkit.Location(world, stats.getLockedX(), stats.getLockedY(), stats.getLockedZ());
            }

            getLogger().warning("玩家 " + player.getName() + " 的位置锁世界不存在或尚未加载: " + stats.getLockedWorld() + "，已清除该无效锁");
            unlockPlayerPosition(player.getUniqueId(), player.getName());
        }

        return null;
    }

    /**
     * 获取所有被锁定位置的玩家
     */
    public java.util.Set<org.bukkit.entity.Player> getLockedPlayers() {
        java.util.Set<org.bukkit.entity.Player> players = new java.util.HashSet<>();
        for (org.bukkit.entity.Player player : getServer().getOnlinePlayers()) {
            if (lockedPositions.containsKey(player.getUniqueId())) {
                players.add(player);
            }
        }
        return players;
    }

    /**
     * 从数据库加载所有位置锁定信息
     */
    public void loadPositionLocks() {
        // 遍历所有在线玩家并检查他们的位置锁定状态
        for (org.bukkit.entity.Player player : getServer().getOnlinePlayers()) {
            PlayerStats stats = databaseManager.getPlayerStats(player.getUniqueId());
            if (stats == null) {
                stats = databaseManager.loadPlayerStats(player.getUniqueId(), player.getName());
            }
            if (stats != null && stats.isPosLocked()) {
                org.bukkit.World world = org.bukkit.Bukkit.getWorld(stats.getLockedWorld());
                if (world != null) {
                    org.bukkit.Location location = new org.bukkit.Location(world, stats.getLockedX(), stats.getLockedY(), stats.getLockedZ());
                    lockedPositions.put(player.getUniqueId(), location);
                } else {
                    getLogger().warning("无法加载玩家 " + player.getName() + " 的位置锁世界: " + stats.getLockedWorld() + "，已清除该无效锁");
                    unlockPlayerPosition(player.getUniqueId(), player.getName());
                }
            }
        }
    }

    /**
     * 锁定玩家的游戏模式
     */
    public void lockPlayerGameMode(org.bukkit.entity.Player player, org.bukkit.GameMode gameMode) {
        lockedGameModes.put(player.getUniqueId(), gameMode);

        PlayerStats stats = getOrLoadPlayerStats(player.getUniqueId(), player.getName());
        if (stats != null) {
            stats.setGameModeLocked(true);
            stats.setLockedGameMode(gameMode.name());
            databaseManager.savePlayerStats(stats);
        }
    }

    /**
     * 解锁玩家的游戏模式
     */
    public void unlockPlayerGameMode(org.bukkit.entity.Player player) {
        lockedGameModes.remove(player.getUniqueId());

        PlayerStats stats = getOrLoadPlayerStats(player.getUniqueId(), player.getName());
        if (stats != null) {
            stats.setGameModeLocked(false);
            stats.setLockedGameMode("");
            databaseManager.savePlayerStats(stats);
        }
    }

    /**
     * 检查玩家游戏模式是否被锁定
     */
    public boolean isPlayerGameModeLocked(org.bukkit.entity.Player player) {
        if (lockedGameModes.containsKey(player.getUniqueId())) {
            return true;
        }
        PlayerStats stats = databaseManager.getPlayerStats(player.getUniqueId());
        return stats != null && stats.isGameModeLocked();
    }

    /**
     * 获取玩家被锁定的游戏模式，未锁定或模式无效时返回 null
     */
    public org.bukkit.GameMode getLockedGameMode(org.bukkit.entity.Player player) {
        org.bukkit.GameMode memoryMode = lockedGameModes.get(player.getUniqueId());
        if (memoryMode != null) {
            return memoryMode;
        }
        PlayerStats stats = databaseManager.getPlayerStats(player.getUniqueId());
        if (stats != null && stats.isGameModeLocked() && stats.getLockedGameMode() != null
            && !stats.getLockedGameMode().isEmpty()) {
            try {
                org.bukkit.GameMode mode = org.bukkit.GameMode.valueOf(stats.getLockedGameMode());
                lockedGameModes.put(player.getUniqueId(), mode);
                return mode;
            } catch (IllegalArgumentException e) {
                getLogger().warning("玩家 " + player.getName() + " 的锁定游戏模式无效: " + stats.getLockedGameMode() + "，已清除该无效锁");
                stats.setGameModeLocked(false);
                stats.setLockedGameMode("");
                databaseManager.savePlayerStats(stats);
            }
        }
        return null;
    }

    /**
     * 从数据库加载在线玩家的游戏模式锁
     */
    public void loadGameModeLocks() {
        for (org.bukkit.entity.Player player : getServer().getOnlinePlayers()) {
            PlayerStats stats = databaseManager.getPlayerStats(player.getUniqueId());
            if (stats != null && stats.isGameModeLocked() && stats.getLockedGameMode() != null
                && !stats.getLockedGameMode().isEmpty()) {
                try {
                    lockedGameModes.put(player.getUniqueId(), org.bukkit.GameMode.valueOf(stats.getLockedGameMode()));
                } catch (IllegalArgumentException e) {
                    getLogger().warning("玩家 " + player.getName() + " 的锁定游戏模式无效: " + stats.getLockedGameMode());
                }
            }
        }
    }

    private PlayerStats getOrLoadPlayerStats(java.util.UUID playerId, String playerName) {
        PlayerStats stats = databaseManager.getPlayerStats(playerId);
        if (stats == null) {
            stats = databaseManager.loadPlayerStats(playerId, playerName);
        }
        return stats;
    }

    public BannedItemsManager getBannedItemsManager() {
        return bannedItemsManager;
    }

    /**
     * 获取GUI管理器实例
     */
    public OrcakGuiManager getGuiManager() {
        return guiManager;
    }

    /**
     * 获取计分板管理器实例
     */
    public ScoreboardManager getScoreboardManager() {
        return scoreboardManager;
    }

    /**
     * 获取飞行命令执行器
     */
    public FlyCommand getFlyCommand() {
        return flyCommand;
    }

    /**
     * 获取 Orcak 命令执行器
     */
    public OrcakCommand getOrcakCommand() {
        return orcakCommand;
    }

    /**
     * 获取数据库管理器实例
     */
    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public VanishManager getVanishManager() {
        return vanishManager;
    }
}
