package top.mcocet.orcak.util;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.*;
import java.io.FileReader;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.ArrayList;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import top.mcocet.orcak.util.PlayerStats;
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
    
    public DatabaseManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.playerStatsCache = new ConcurrentHashMap<>();
        this.playerLoginTimes = new ConcurrentHashMap<>();
        initializeDatabase();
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
     * 保存或更新玩家统计数据
     */
    public synchronized void savePlayerStats(PlayerStats stats) {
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
        
        database.savePlayerStats(data);
        playerStatsCache.put(stats.getPlayerId(), stats);
    }
    
    /**
     * 从数据库加载玩家统计数据
     */
    public synchronized PlayerStats loadPlayerStats(UUID playerId, String playerName) {
        // 先检查缓存
        if (playerStatsCache.containsKey(playerId)) {
            return playerStatsCache.get(playerId);
        }
        
        PlayerStatsData data = database.loadPlayerStats(playerId, playerName);
        
        if (data != null) {
            PlayerStats stats = new PlayerStats(
                playerId,
                playerName,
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
            
            playerStatsCache.put(playerId, stats);
            return stats;
        }
        
        // 如果数据库中不存在，创建新的统计数据
        PlayerStats newStats = new PlayerStats(playerId, playerName);
        playerStatsCache.put(playerId, newStats);
        return newStats;
    }
    
    /**
     * 记录玩家登录
     */
    public void onPlayerLogin(UUID playerId, String playerName) {
        playerLoginTimes.put(playerId, System.currentTimeMillis());
        
        // 加载或创建玩家数据
        PlayerStats stats = loadPlayerStats(playerId, playerName);
        stats.setLastLoginTime(System.currentTimeMillis());
        savePlayerStats(stats);
    }
    
    /**
     * 更新玩家游戏时长（每秒调用）
     */
    public void updatePlayTime(UUID playerId) {
        PlayerStats stats = playerStatsCache.get(playerId);
        if (stats != null) {
            stats.addPlayTime(1); // 增加1秒
            // 这里可以选择是否每秒都写入数据库，为了性能通常建议只在内存累加，定期保存
            // 如果希望实时性极高，可以取消下面这行的注释，但会增加数据库压力
            // savePlayerStats(stats);
        }
    }
    
    /**
     * 记录玩家登出
     */
    public void onPlayerLogout(UUID playerId, String playerName) {
        playerLoginTimes.remove(playerId);
        
        PlayerStats stats = playerStatsCache.get(playerId);
        if (stats != null) {
            savePlayerStats(stats);
        }
    }
    
    /**
     * 记录玩家击杀
     */
    public void onPlayerKill(UUID killerId, String killerName) {
        PlayerStats stats = playerStatsCache.get(killerId);
        if (stats != null) {
            stats.addKill();
            savePlayerStats(stats);
        }
    }
    
    /**
     * 记录玩家死亡
     */
    public void onPlayerDeath(UUID playerId, String playerName) {
        PlayerStats stats = playerStatsCache.get(playerId);
        if (stats != null) {
            stats.addDeath();
            savePlayerStats(stats);
        }
    }
    
    /**
     * 获取玩家统计数据（包含实时在线时长）
     */
    public PlayerStats getPlayerStats(UUID playerId) {
        PlayerStats stats = playerStatsCache.get(playerId);
        if (stats != null) {
            // 由于我们已经在 updatePlayTime 中每秒更新内存，直接返回缓存即可
            return stats;
        }
        return stats;
    }
    
    /**
     * 关闭数据库连接
     */
    public synchronized void close() {
        // 保存所有在线玩家的数据；单个玩家保存失败不能阻止关闭连接
        for (PlayerStats stats : new ArrayList<>(playerStatsCache.values())) {
            try {
                savePlayerStats(stats);
            } catch (RuntimeException e) {
                plugin.getLogger().severe("关闭数据库前保存玩家数据失败: " + stats.getPlayerName() + " - " + e.getMessage());
            }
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
        JSONObject root = (JSONObject) parser.parse(new FileReader(statFile));
        JSONObject stats = (JSONObject) root.get("stats");
        
        long playTimeTicks = 0;
        int kills = 0;
        int deaths = 0;
        
        if (stats != null) {
            // 解析游玩时间 (minecraft:play_time)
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
     * 检查玩家是否被禁言
     */
    public synchronized boolean isPlayerMuted(UUID playerId) {
        PlayerStats stats = playerStatsCache.get(playerId);
        if (stats != null) {
            return stats.isMuted();
        }
        return false;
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
        PlayerStats stats = playerStatsCache.get(playerId);
        if (stats != null) {
            return stats.isTitleLocked();
        }
        return false;
    }
    
    /**
     * 获取玩家称号
     */
    public synchronized String getPlayerTitle(UUID playerId) {
        PlayerStats stats = playerStatsCache.get(playerId);
        if (stats != null) {
            return stats.getTitle();
        }
        return "";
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
}
