package top.mcocet.orcak.database;

import org.bukkit.plugin.java.JavaPlugin;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 数据库接口
 * 定义所有数据库操作的标准接口，支持 SQLite 和 MySQL 实现
 */
public interface Database {

    /**
     * 初始化数据库连接和表结构
     */
    void initialize(JavaPlugin plugin);

    /**
     * 获取数据库连接
     */
    Connection getConnection();

    /**
     * 关闭数据库连接
     */
    void close();

    /**
     * 获取数据库类型名称
     */
    String getType();

    // ==================== 玩家统计操作 ====================

    void savePlayerStats(PlayerStatsData stats);

    PlayerStatsData loadPlayerStats(UUID playerId, String playerName);

    boolean updatePlayerStat(UUID playerId, String playerName, String field, long value);

    // ==================== 聊天颜色 ====================

    boolean setPlayerChatColor(UUID playerId, String playerName, String nameColor, String messageColor);

    // ==================== 禁言管理 ====================

    boolean mutePlayer(UUID playerId, String playerName);

    boolean unmutePlayer(UUID playerId, String playerName);

    boolean isPlayerMuted(UUID playerId);

    // ==================== 称号管理 ====================

    boolean setPlayerTitle(UUID playerId, String playerName, String title);

    boolean lockPlayerTitle(UUID playerId, String playerName);

    boolean unlockPlayerTitle(UUID playerId, String playerName);

    boolean isPlayerTitleLocked(UUID playerId);

    String getPlayerTitle(UUID playerId);

    // ==================== 查询操作 ====================

    List<Map<String, Object>> getAllPlayers();

    Map<String, Object> getPlayerIpInfo(String playerName);

    List<Map<String, Object>> getAllStatsPlayers();

    // ==================== 迁移支持 ====================

    /**
     * 导出所有玩家数据
     */
    List<PlayerStatsData> exportAllPlayerStats();

    /**
     * 批量导入玩家数据
     */
    int importPlayerStats(List<PlayerStatsData> statsList);

    /**
     * 删除玩家数据
     */
    boolean deletePlayerStats(UUID playerId);

    /**
     * 检查数据库连接是否健康
     */
    boolean isHealthy();
}
