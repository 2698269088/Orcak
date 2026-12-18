package top.mcocet.orcak.util;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import top.mcocet.orcak.Orcak;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.*;
import java.io.FileReader;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import top.mcocet.orcak.database.Database;
import top.mcocet.orcak.database.DatabaseFactory;
import top.mcocet.orcak.database.PlayerStatsData;

/**
 * 数据库管理类
 * 负责玩家数据的存储和读取，支持 SQLite 和 MySQL
 */
public class DatabaseManager {
    
    private final JavaPlugin plugin;
    private Database database;
    private final Map<UUID, PlayerStats> playerStatsCache;
    private final Map<UUID, Long> playerLoginTimes; // 记录玩家登录时间
    private static final long KEEP_ALIVE_INTERVAL_MINUTES = 5L;
    private static final String BACKUP_FOLDER = "backup";
    private static final String BACKUP_FILE_NAME = "pending-player-saves.json";
    private Object keepAliveTask;
    // 保存失败待恢复的数据，key=玩家UUID；写入备份文件并保留到成功写入数据库
    private final Map<UUID, PlayerStatsData> pendingSaves = new LinkedHashMap<>();
    
    public DatabaseManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.playerStatsCache = new ConcurrentHashMap<>();
        this.playerLoginTimes = new ConcurrentHashMap<>();
        initializeDatabase();
        restorePendingSaves();
        startKeepAlive();
    }

    /**
     * 定时心跳：避免 MySQL 因 wait_timeout 断开空闲连接，
     * 连接失效时由数据库层自动重建
     */
    private void startKeepAlive() {
        if (plugin instanceof Orcak && ((Orcak) plugin).isFolia()) {
            keepAliveTask = Bukkit.getAsyncScheduler().runAtFixedRate(plugin,
                task -> database.ping(),
                KEEP_ALIVE_INTERVAL_MINUTES, KEEP_ALIVE_INTERVAL_MINUTES, TimeUnit.MINUTES);
        } else {
            long periodTicks = KEEP_ALIVE_INTERVAL_MINUTES * 60L * 20L;
            keepAliveTask = Bukkit.getScheduler().runTaskTimerAsynchronously(
                plugin, () -> database.ping(), periodTicks, periodTicks);
        }
    }

    private void cancelKeepAlive() {
        Object task = keepAliveTask;
        keepAliveTask = null;
        if (task instanceof BukkitTask) {
            ((BukkitTask) task).cancel();
        } else if (task instanceof io.papermc.paper.threadedregions.scheduler.ScheduledTask) {
            ((io.papermc.paper.threadedregions.scheduler.ScheduledTask) task).cancel();
        }
    }
    
    /**
     * 初始化数据库连接和表结构
     */
    private void initializeDatabase() {
        String dbType = plugin.getConfig().getString("database.type", "sqlite");
        Map<String, Object> dbConfig = new HashMap<>();
        
        if (dbType.equalsIgnoreCase("mysql")) {
            dbConfig.put("host", plugin.getConfig().getString("database.mysql.host", "localhost"));
            dbConfig.put("port", plugin.getConfig().getInt("database.mysql.port", 3306));
            dbConfig.put("database", plugin.getConfig().getString("database.mysql.database", "orcak"));
            dbConfig.put("username", plugin.getConfig().getString("database.mysql.username", "root"));
            dbConfig.put("password", plugin.getConfig().getString("database.mysql.password", ""));
            dbConfig.put("use-ssl", plugin.getConfig().getBoolean("database.mysql.use-ssl", false));
        }
        
        this.database = DatabaseFactory.createDatabase(plugin, dbType, dbConfig);
    }
    
    /**
     * 获取数据库类型
     */
    public String getDatabaseType() {
        return database != null ? database.getType() : "unknown";
    }
    
    /**
     * 获取数据库连接（供需要直接操作数据库的监听器使用）
     */
    public Connection getConnection() {
        return database != null ? database.getConnection() : null;
    }
    
    /**
     * 导出所有玩家数据（用于迁移）
     */
    public synchronized List<PlayerStatsData> exportAllPlayerStats() {
        return database.exportAllPlayerStats();
    }
    
    /**
     * 保存或更新玩家统计数据；写入数据库失败时转存到 JSON 备份文件，等待下次启动恢复
     */
    public synchronized void savePlayerStats(PlayerStats stats) {
        PlayerStatsData data = toData(stats);
        try {
            database.savePlayerStats(data);
        } catch (RuntimeException e) {
            playerStatsCache.put(stats.getPlayerId(), stats);
            if (backupFailedSave(data)) {
                plugin.getLogger().warning("玩家 " + stats.getPlayerName()
                    + " 的数据保存失败，已写入备份文件 " + getBackupFilePath()
                    + "，将在下次启动时自动恢复");
                return;
            }
            throw e;
        }
        playerStatsCache.put(stats.getPlayerId(), stats);
        // 数据已成功落库，移除该玩家之前遗留的备份条目
        if (pendingSaves.remove(stats.getPlayerId()) != null) {
            saveBackupFile();
        }
    }

    private File getBackupFile() {
        return new File(new File(plugin.getDataFolder(), BACKUP_FOLDER), BACKUP_FILE_NAME);
    }

    private String getBackupFilePath() {
        return getBackupFile().getPath();
    }

    /**
     * 记录一次保存失败的数据并立即写入备份文件
     * @return 备份文件是否写入成功
     */
    private synchronized boolean backupFailedSave(PlayerStatsData data) {
        pendingSaves.put(data.getPlayerId(), data);
        return saveBackupFile();
    }

    /**
     * 将待恢复数据以 JSON 原子写入备份文件；全部恢复后删除备份文件
     */
    private synchronized boolean saveBackupFile() {
        File file = getBackupFile();
        try {
            if (pendingSaves.isEmpty()) {
                if (file.exists() && !file.delete()) {
                    plugin.getLogger().warning("删除已恢复完毕的备份文件失败: " + file.getPath());
                }
                return true;
            }

            File parent = file.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IOException("无法创建备份目录: " + parent.getPath());
            }

            JSONArray array = new JSONArray();
            for (PlayerStatsData data : pendingSaves.values()) {
                array.add(toJson(data));
            }

            Path target = file.toPath();
            Path temp = target.resolveSibling(file.getName() + ".tmp");
            Files.write(temp, array.toJSONString().getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (Exception e) {
            plugin.getLogger().severe("写入玩家数据备份文件失败: " + e.getMessage());
            return false;
        }
    }

    /**
     * 从备份文件加载待恢复数据，并尝试写入数据库；未能恢复的条目继续保留在备份文件中
     */
    private synchronized void restorePendingSaves() {
        File file = getBackupFile();
        if (!file.exists()) {
            return;
        }

        try {
            String content = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            if (content.trim().isEmpty()) {
                return;
            }
            Object parsed = new JSONParser().parse(content);
            if (!(parsed instanceof JSONArray)) {
                throw new IOException("备份文件格式不是 JSON 数组");
            }
            JSONArray array = (JSONArray) parsed;
            for (Object item : array) {
                if (!(item instanceof JSONObject)) {
                    plugin.getLogger().warning("备份文件中存在无效条目，已忽略");
                    continue;
                }
                try {
                    PlayerStatsData data = fromJson((JSONObject) item);
                    if (data != null) {
                        pendingSaves.put(data.getPlayerId(), data);
                    }
                } catch (Exception e) {
                    plugin.getLogger().warning("解析备份文件条目失败，已忽略: " + e.getMessage());
                }
            }
        } catch (Exception e) {
            File corrupt = new File(file.getParentFile(), file.getName() + ".corrupt-" + System.currentTimeMillis());
            try {
                Files.move(file.toPath(), corrupt.toPath(), StandardCopyOption.REPLACE_EXISTING);
                plugin.getLogger().severe("读取玩家数据备份文件失败，原文件已重命名保留为: "
                    + corrupt.getPath() + " - " + e.getMessage());
            } catch (IOException moveError) {
                plugin.getLogger().severe("读取玩家数据备份文件失败且无法移动损坏文件: "
                    + file.getPath() + " - " + e.getMessage());
            }
            return;
        }

        if (pendingSaves.isEmpty()) {
            saveBackupFile();
            return;
        }

        int restored = 0;
        for (UUID playerId : new ArrayList<>(pendingSaves.keySet())) {
            PlayerStatsData data = pendingSaves.get(playerId);
            try {
                database.savePlayerStats(data);
                pendingSaves.remove(playerId);
                restored++;
            } catch (RuntimeException e) {
                plugin.getLogger().severe("恢复玩家备份数据失败: " + data.getPlayerName() + " - " + e.getMessage());
            }
        }

        saveBackupFile();
        if (restored > 0) {
            plugin.getLogger().info("已从备份文件恢复 " + restored + " 条玩家数据");
        }
        if (!pendingSaves.isEmpty()) {
            plugin.getLogger().warning("仍有 " + pendingSaves.size() + " 条玩家数据未能恢复，已保留在备份文件 "
                + getBackupFilePath() + " 中");
        }
    }

    private static JSONObject toJson(PlayerStatsData data) {
        JSONObject obj = new JSONObject();
        obj.put("player_uuid", data.getPlayerId().toString());
        obj.put("player_name", data.getPlayerName());
        obj.put("play_time", data.getPlayTime());
        obj.put("last_login_time", data.getLastLoginTime());
        obj.put("kills", data.getKills());
        obj.put("deaths", data.getDeaths());
        obj.put("name_color", data.getNameColor());
        obj.put("message_color", data.getMessageColor());
        obj.put("is_muted", data.isMuted());
        obj.put("is_pos_locked", data.isPosLocked());
        obj.put("locked_world", data.getLockedWorld());
        obj.put("locked_x", data.getLockedX());
        obj.put("locked_y", data.getLockedY());
        obj.put("locked_z", data.getLockedZ());
        obj.put("title", data.getTitle());
        obj.put("title_locked", data.isTitleLocked());
        obj.put("is_gamemode_locked", data.isGameModeLocked());
        obj.put("locked_gamemode", data.getLockedGameMode());
        obj.put("backup_time", System.currentTimeMillis());
        return obj;
    }

    private static PlayerStatsData fromJson(JSONObject obj) {
        Object uuidValue = obj.get("player_uuid");
        if (uuidValue == null) {
            return null;
        }
        UUID playerId = UUID.fromString(String.valueOf(uuidValue));
        String playerName = getString(obj, "player_name", "Unknown");
        PlayerStatsData data = new PlayerStatsData(playerId, playerName);
        data.setPlayTime(getLong(obj, "play_time", 0L));
        data.setLastLoginTime(getLong(obj, "last_login_time", 0L));
        data.setKills((int) getLong(obj, "kills", 0L));
        data.setDeaths((int) getLong(obj, "deaths", 0L));
        data.setNameColor(getString(obj, "name_color", "&f"));
        data.setMessageColor(getString(obj, "message_color", "&7"));
        data.setMuted(getBoolean(obj, "is_muted", false));
        data.setPosLocked(getBoolean(obj, "is_pos_locked", false));
        data.setLockedWorld(getString(obj, "locked_world", ""));
        data.setLockedX(getDouble(obj, "locked_x", 0.0));
        data.setLockedY(getDouble(obj, "locked_y", 0.0));
        data.setLockedZ(getDouble(obj, "locked_z", 0.0));
        data.setTitle(getString(obj, "title", ""));
        data.setTitleLocked(getBoolean(obj, "title_locked", false));
        data.setGameModeLocked(getBoolean(obj, "is_gamemode_locked", false));
        data.setLockedGameMode(getString(obj, "locked_gamemode", ""));
        return data;
    }

    private static long getLong(JSONObject obj, String key, long defaultValue) {
        Object value = obj.get(key);
        return value instanceof Number ? ((Number) value).longValue() : defaultValue;
    }

    private static double getDouble(JSONObject obj, String key, double defaultValue) {
        Object value = obj.get(key);
        return value instanceof Number ? ((Number) value).doubleValue() : defaultValue;
    }

    private static boolean getBoolean(JSONObject obj, String key, boolean defaultValue) {
        Object value = obj.get(key);
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }
        return defaultValue;
    }

    private static String getString(JSONObject obj, String key, String defaultValue) {
        Object value = obj.get(key);
        return value != null ? String.valueOf(value) : defaultValue;
    }
    
    private PlayerStatsData toData(PlayerStats stats) {
        PlayerStatsData data = new PlayerStatsData(stats.getPlayerId(), stats.getPlayerName());
        data.setPlayTime(stats.getPlayTime());
        data.setLastLoginTime(stats.getLastLoginTime());
        data.setKills(stats.getKills());
        data.setDeaths(stats.getDeaths());
        data.setNameColor(stats.getNameColor());
        data.setMessageColor(stats.getMessageColor());
        data.setMuted(stats.isMuted());
        data.setPosLocked(stats.isPosLocked());
        data.setLockedWorld(stats.getLockedWorld());
        data.setLockedX(stats.getLockedX());
        data.setLockedY(stats.getLockedY());
        data.setLockedZ(stats.getLockedZ());
        data.setTitle(stats.getTitle());
        data.setTitleLocked(stats.isTitleLocked());
        data.setGameModeLocked(stats.isGameModeLocked());
        data.setLockedGameMode(stats.getLockedGameMode());
        return data;
    }
    
    private PlayerStats toStats(PlayerStatsData data) {
        PlayerStats stats = new PlayerStats(
            data.getPlayerId(),
            data.getPlayerName(),
            data.getPlayTime(),
            data.getLastLoginTime(),
            data.getKills(),
            data.getDeaths(),
            data.getNameColor(),
            data.getMessageColor(),
            data.isMuted()
        );
        stats.setPosLocked(data.isPosLocked());
        stats.setLockedWorld(data.getLockedWorld());
        stats.setLockedX(data.getLockedX());
        stats.setLockedY(data.getLockedY());
        stats.setLockedZ(data.getLockedZ());
        stats.setTitle(data.getTitle());
        stats.setTitleLocked(data.isTitleLocked());
        stats.setGameModeLocked(data.isGameModeLocked());
        stats.setLockedGameMode(data.getLockedGameMode());
        return stats;
    }
    
    /**
     * 从数据库加载玩家统计数据
     */
    public synchronized PlayerStats loadPlayerStats(UUID playerId, String playerName) {
        // 先检查缓存
        PlayerStats cached = playerStatsCache.get(playerId);
        if (cached != null) {
            return cached;
        }
        
        PlayerStatsData data = database.loadPlayerStats(playerId, playerName);
        if (data != null) {
            PlayerStats stats = toStats(data);
            playerStatsCache.put(playerId, stats);
            return stats;
        }
        
        // 如果数据库中不存在，创建新的统计数据（暂不落库）
        return new PlayerStats(playerId, playerName);
    }
    
    /**
     * 记录玩家登录
     */
    public synchronized void onPlayerLogin(UUID playerId, String playerName) {
        playerLoginTimes.put(playerId, System.currentTimeMillis());
        
        // 加载或创建玩家数据
        PlayerStats stats = loadPlayerStats(playerId, playerName);
        stats.setLastLoginTime(System.currentTimeMillis());
        savePlayerStats(stats);
    }
    
    /**
     * 更新玩家游戏时长（每秒调用）
     */
    public synchronized void updatePlayTime(UUID playerId) {
        PlayerStats stats = playerStatsCache.get(playerId);
        if (stats != null) {
            stats.addPlayTime(1); // 增加1秒
        }
    }
    
    /**
     * 记录玩家登出
     */
    public synchronized void onPlayerLogout(UUID playerId, String playerName) {
        playerLoginTimes.remove(playerId);
        
        PlayerStats stats = playerStatsCache.get(playerId);
        if (stats != null) {
            savePlayerStats(stats);
            // 释放离线玩家缓存，下次需要时从数据库重新加载
            playerStatsCache.remove(playerId);
        }
    }
    
    /**
     * 记录玩家击杀
     */
    public synchronized void onPlayerKill(UUID killerId, String killerName) {
        PlayerStats stats = playerStatsCache.get(killerId);
        if (stats != null) {
            stats.addKill();
            savePlayerStats(stats);
        }
    }
    
    /**
     * 记录玩家死亡
     */
    public synchronized void onPlayerDeath(UUID playerId, String playerName) {
        PlayerStats stats = playerStatsCache.get(playerId);
        if (stats != null) {
            stats.addDeath();
            savePlayerStats(stats);
        }
    }
    
    /**
     * 获取玩家统计数据；缓存未命中时从数据库加载，数据库也不存在记录时返回 null
     */
    public synchronized PlayerStats getPlayerStats(UUID playerId) {
        PlayerStats cached = playerStatsCache.get(playerId);
        if (cached != null) {
            return cached;
        }
        PlayerStatsData data = database.loadPlayerStats(playerId, null);
        if (data == null) {
            return null;
        }
        PlayerStats stats = toStats(data);
        playerStatsCache.put(playerId, stats);
        return stats;
    }
    
    /**
     * 关闭数据库连接
     */
    public synchronized void close() {
        cancelKeepAlive();

        // 保存所有在线玩家的数据；单个玩家保存失败不能阻止关闭连接
        for (PlayerStats stats : new ArrayList<>(playerStatsCache.values())) {
            try {
                savePlayerStats(stats);
            } catch (RuntimeException e) {
                plugin.getLogger().severe("关闭数据库前保存玩家数据失败: " + stats.getPlayerName() + " - " + e.getMessage());
            }
        }

        if (!pendingSaves.isEmpty()) {
            saveBackupFile();
        }

        if (database != null) {
            database.close();
        }
    }
    
    /**
     * 从原版 JSON 统计文件同步数据到插件数据库（单个玩家）
     */
    public synchronized int syncFromVanilla(UUID playerId, String playerName) {
        File statsDir = new File(plugin.getServer().getWorlds().get(0).getWorldFolder(), "stats");
        File statFile = new File(statsDir, playerId.toString() + ".json");
        
        if (!statFile.exists()) {
            return -1; // 文件不存在
        }
        
        try {
            return parseAndSaveStats(statFile, playerId, playerName);
        } catch (Exception e) {
            plugin.getLogger().severe("同步玩家 " + playerName + " 的原版数据失败: " + e.getMessage());
            return 0; // 发生错误
        }
    }
    
    /**
     * 同步所有玩家的原版数据
     */
    public synchronized int syncAllFromVanilla() {
        File statsDir = new File(plugin.getServer().getWorlds().get(0).getWorldFolder(), "stats");
        if (!statsDir.exists()) {
            return 0;
        }
        
        File[] files = statsDir.listFiles((dir, name) -> name.endsWith(".json"));
        if (files == null || files.length == 0) {
            return 0;
        }
        
        int successCount = 0;
        for (File file : files) {
            try {
                String uuidStr = file.getName().replace(".json", "");
                UUID playerId = UUID.fromString(uuidStr);
                String playerName = plugin.getServer().getOfflinePlayer(playerId).getName();
                if (playerName == null) playerName = "Unknown";
                
                if (parseAndSaveStats(file, playerId, playerName) == 1) {
                    successCount++;
                }
            } catch (Exception e) {
                plugin.getLogger().warning("同步文件 " + file.getName() + " 时出错: " + e.getMessage());
            }
        }
        return successCount;
    }
    
    /**
     * 解析并保存统计数据的通用方法
     */
    private int parseAndSaveStats(File statFile, UUID playerId, String playerName) throws Exception {
        JSONParser parser = new JSONParser();
        JSONObject root;
        try (FileReader reader = new FileReader(statFile)) {
            root = (JSONObject) parser.parse(reader);
        }
        JSONObject stats = (JSONObject) root.get("stats");
        
        long playTimeTicks = 0;
        int kills = 0;
        int deaths = 0;
        
        if (stats != null) {
            // 解析游玩时间 (minecraft:play_one_minute)
            JSONObject general = (JSONObject) stats.get("minecraft:custom");
            if (general != null) {
                Number time = (Number) general.get("minecraft:play_one_minute");
                if (time != null) playTimeTicks = time.longValue();
            }
            
            // 解析击杀数 (minecraft:killed)
            JSONObject killed = (JSONObject) stats.get("minecraft:killed");
            if (killed != null) {
                for (Object value : killed.values()) {
                    kills += ((Number) value).intValue();
                }
            }
            
            // 解析死亡数 (minecraft:deaths)
            Number deathCount = (Number) ((JSONObject) stats.getOrDefault("minecraft:custom", new JSONObject())).get("minecraft:deaths");
            if (deathCount != null) deaths = deathCount.intValue();
            
            // 解析玩家击杀数 (minecraft:player_kills)
            Number playerKills = (Number) ((JSONObject) stats.getOrDefault("minecraft:custom", new JSONObject())).get("minecraft:player_kills");
            if (playerKills != null) kills = playerKills.intValue(); // 优先使用专门的玩家击杀数
        }
        
        long playTimeSeconds = playTimeTicks / 20;
        
        PlayerStats existingStats = loadPlayerStats(playerId, playerName);
        existingStats.setPlayTime(playTimeSeconds);
        existingStats.setKills(kills);
        existingStats.setDeaths(deaths);
        savePlayerStats(existingStats);
        
        return 1;
    }
    
    /**
     * 手动修改玩家统计数据
     */
    public synchronized boolean updatePlayerStat(UUID playerId, String playerName, String field, long value) {
        PlayerStats stats = loadPlayerStats(playerId, playerName);
        
        switch (field.toLowerCase()) {
            case "playtime":
            case "time":
                stats.setPlayTime(value);
                break;
            case "kills":
            case "kill":
                stats.setKills((int) value);
                break;
            case "deaths":
            case "death":
                stats.setDeaths((int) value);
                break;
            default:
                return false;
        }
        
        savePlayerStats(stats);
        return true;
    }
    
    /**
     * 设置玩家聊天颜色
     */
    public synchronized boolean setPlayerChatColor(UUID playerId, String playerName, String nameColor, String messageColor) {
        PlayerStats stats = loadPlayerStats(playerId, playerName);
        
        if (nameColor != null) {
            stats.setNameColor(nameColor);
        }
        if (messageColor != null) {
            stats.setMessageColor(messageColor);
        }
        
        savePlayerStats(stats);
        return true;
    }
    
    /**
     * 禁言玩家
     */
    public synchronized boolean mutePlayer(UUID playerId, String playerName) {
        PlayerStats stats = loadPlayerStats(playerId, playerName);
        stats.setMuted(true);
        savePlayerStats(stats);
        return true;
    }
    
    /**
     * 取消禁言玩家
     */
    public synchronized boolean unmutePlayer(UUID playerId, String playerName) {
        PlayerStats stats = loadPlayerStats(playerId, playerName);
        stats.setMuted(false);
        savePlayerStats(stats);
        return true;
    }
    
    /**
     * 检查玩家是否被禁言（缓存未命中时回退查询数据库）
     */
    public synchronized boolean isPlayerMuted(UUID playerId) {
        PlayerStats stats = getPlayerStats(playerId);
        return stats != null && stats.isMuted();
    }
    
    /**
     * 设置玩家称号
     */
    public synchronized boolean setPlayerTitle(UUID playerId, String playerName, String title) {
        PlayerStats stats = loadPlayerStats(playerId, playerName);
        stats.setTitle(title);
        savePlayerStats(stats);
        return true;
    }
    
    /**
     * 锁定玩家称号
     */
    public synchronized boolean lockPlayerTitle(UUID playerId, String playerName) {
        PlayerStats stats = loadPlayerStats(playerId, playerName);
        stats.setTitleLocked(true);
        savePlayerStats(stats);
        return true;
    }
    
    /**
     * 解锁玩家称号
     */
    public synchronized boolean unlockPlayerTitle(UUID playerId, String playerName) {
        PlayerStats stats = loadPlayerStats(playerId, playerName);
        stats.setTitleLocked(false);
        savePlayerStats(stats);
        return true;
    }
    
    /**
     * 检查玩家称号是否被锁定
     */
    public synchronized boolean isPlayerTitleLocked(UUID playerId) {
        PlayerStats stats = getPlayerStats(playerId);
        return stats != null && stats.isTitleLocked();
    }
    
    /**
     * 获取玩家称号
     */
    public synchronized String getPlayerTitle(UUID playerId) {
        PlayerStats stats = getPlayerStats(playerId);
        return stats != null ? stats.getTitle() : "";
    }

    /**
     * 删除玩家数据
     */
    public synchronized boolean deletePlayerStats(UUID playerId) {
        // 从缓存中移除
        playerStatsCache.remove(playerId);
        playerLoginTimes.remove(playerId);
        
        // 从数据库中删除
        return database.deletePlayerStats(playerId);
    }

    /**
     * 获取所有玩家列表（来自 player_ips 表）
     */
    public synchronized java.util.List<Map<String, Object>> getAllPlayers() {
        return database.getAllPlayers();
    }

    /**
     * 获取指定玩家的IP详细信息（来自 player_ips 表）
     */
    public synchronized Map<String, Object> getPlayerIpInfo(String playerName) {
        return database.getPlayerIpInfo(playerName);
    }

    /**
     * 获取 player_stats 表中的所有玩家列表（包含没有IP记录的玩家）
     */
    public synchronized java.util.List<Map<String, Object>> getAllStatsPlayers() {
        return database.getAllStatsPlayers();
    }

    // ==================== player_ips 表操作 ====================

    public synchronized boolean isPlayerRegistered(String playerUuid) {
        return database.isPlayerRegistered(playerUuid);
    }

    public synchronized int getRegistrationCountByIp(String ip) {
        return database.getRegistrationCountByIp(ip);
    }

    /**
     * 更新玩家IP记录到数据库
     * 规则：
     * 1. 新玩家：记录当前IP为首次登录IP（注册IP）
     * 2. 已有玩家但 first_ip 为空：将当前IP作为首次登录IP（兼容旧数据）
     * 3. 已有玩家且 first_ip 已存在：只更新最后登录时间和登录次数
     */
    public synchronized void updatePlayerIpRecord(String playerUuid, String playerName, String ip) {
        database.updatePlayerIpRecord(playerUuid, playerName, ip);
    }
}
