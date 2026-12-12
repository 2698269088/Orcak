package top.mcocet.orcak.database;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.*;
import java.util.*;

/**
 * SQLite 数据库实现
 */
public class SQLiteDatabase implements Database {

    private JavaPlugin plugin;
    private Connection connection;

    @Override
    public void initialize(JavaPlugin plugin) {
        this.plugin = plugin;
        try {
            File dataFolder = plugin.getDataFolder();
            if (!dataFolder.exists()) {
                dataFolder.mkdirs();
            }

            File dbFile = new File(dataFolder, "players.db");
            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());

            try (Statement stmt = requireConnection().createStatement()) {
                stmt.execute("PRAGMA journal_mode=WAL;");
                stmt.execute("PRAGMA foreign_keys=ON;");
            }

            createTables();
            plugin.getLogger().info("SQLite数据库初始化成功！");
        } catch (Exception e) {
            plugin.getLogger().severe("SQLite数据库初始化失败: " + e.getMessage());
            e.printStackTrace();
            close();
            throw new DatabaseAccessException("SQLite数据库初始化失败", e);
        }
    }

    private void createTables() throws SQLException {
        String createStatsTable = """
            CREATE TABLE IF NOT EXISTS player_stats (
                player_uuid TEXT PRIMARY KEY,
                player_name TEXT NOT NULL,
                play_time INTEGER DEFAULT 0,
                last_login_time INTEGER DEFAULT 0,
                kills INTEGER DEFAULT 0,
                deaths INTEGER DEFAULT 0,
                name_color TEXT DEFAULT '&f',
                message_color TEXT DEFAULT '&7',
                is_muted INTEGER DEFAULT 0,
                is_pos_locked INTEGER DEFAULT 0,
                locked_world TEXT DEFAULT '',
                locked_x REAL DEFAULT 0.0,
                locked_y REAL DEFAULT 0.0,
                locked_z REAL DEFAULT 0.0,
                title TEXT DEFAULT '',
                title_locked INTEGER DEFAULT 0,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            );
            """;

        String createIpTable = """
            CREATE TABLE IF NOT EXISTS player_ips (
                player_uuid TEXT PRIMARY KEY,
                player_name TEXT NOT NULL,
                ip_address TEXT,
                first_ip TEXT,
                first_login_time INTEGER DEFAULT 0,
                last_login_time INTEGER DEFAULT 0,
                login_count INTEGER DEFAULT 0
            );
            """;

        try (Statement stmt = requireConnection().createStatement()) {
            stmt.execute(createStatsTable);
            stmt.execute(createIpTable);
            migrateColumns();
        }
    }

    private void migrateColumns() {
        String[] columns = {
            "ALTER TABLE player_stats ADD COLUMN name_color TEXT DEFAULT '&f';",
            "ALTER TABLE player_stats ADD COLUMN message_color TEXT DEFAULT '&7';",
            "ALTER TABLE player_stats ADD COLUMN is_muted INTEGER DEFAULT 0;",
            "ALTER TABLE player_stats ADD COLUMN is_pos_locked INTEGER DEFAULT 0;",
            "ALTER TABLE player_stats ADD COLUMN locked_world TEXT DEFAULT '';",
            "ALTER TABLE player_stats ADD COLUMN locked_x REAL DEFAULT 0.0;",
            "ALTER TABLE player_stats ADD COLUMN locked_y REAL DEFAULT 0.0;",
            "ALTER TABLE player_stats ADD COLUMN locked_z REAL DEFAULT 0.0;",
            "ALTER TABLE player_stats ADD COLUMN title TEXT DEFAULT '';",
            "ALTER TABLE player_stats ADD COLUMN title_locked INTEGER DEFAULT 0;"
        };

        for (String sql : columns) {
            try (Statement stmt = requireConnection().createStatement()) {
                stmt.execute(sql);
            } catch (SQLException e) {
                // 列已存在，忽略错误
            }
        }
    }

    @Override
    public Connection getConnection() {
        try {
            if (connection == null || connection.isClosed()) {
                File dbFile = new File(plugin.getDataFolder(), "players.db");
                connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
                try (Statement stmt = requireConnection().createStatement()) {
                    stmt.execute("PRAGMA journal_mode=WAL;");
                    stmt.execute("PRAGMA foreign_keys=ON;");
                }
            }
            return connection;
        } catch (SQLException e) {
            plugin.getLogger().severe("获取数据库连接失败: " + e.getMessage());
            return null;
        }
    }

    private Connection requireConnection() {
        Connection current = getConnection();
        if (current == null) {
            throw new DatabaseAccessException("SQLite 数据库连接不可用");
        }
        return current;
    }

    @Override
    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
                plugin.getLogger().info("SQLite数据库连接已关闭");
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("关闭数据库连接失败: " + e.getMessage());
        }
    }

    @Override
    public String getType() {
        return "SQLite";
    }

    @Override
    public boolean isHealthy() {
        try {
            return connection != null && !connection.isClosed();
        } catch (SQLException e) {
            return false;
        }
    }

    @Override
    public void savePlayerStats(PlayerStatsData stats) {
        String sql = """
            INSERT INTO player_stats (player_uuid, player_name, play_time, last_login_time, kills, deaths, name_color, message_color, is_muted, is_pos_locked, locked_world, locked_x, locked_y, locked_z, title, title_locked, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
            ON CONFLICT(player_uuid) DO UPDATE SET
                player_name = excluded.player_name,
                play_time = excluded.play_time,
                last_login_time = excluded.last_login_time,
                kills = excluded.kills,
                deaths = excluded.deaths,
                name_color = excluded.name_color,
                message_color = excluded.message_color,
                is_muted = excluded.is_muted,
                is_pos_locked = excluded.is_pos_locked,
                locked_world = excluded.locked_world,
                locked_x = excluded.locked_x,
                locked_y = excluded.locked_y,
                locked_z = excluded.locked_z,
                title = excluded.title,
                title_locked = excluded.title_locked,
                updated_at = CURRENT_TIMESTAMP;
            """;

        try (PreparedStatement pstmt = requireConnection().prepareStatement(sql)) {
            pstmt.setString(1, stats.getPlayerId().toString());
            pstmt.setString(2, stats.getPlayerName());
            pstmt.setLong(3, stats.getPlayTime());
            pstmt.setLong(4, stats.getLastLoginTime());
            pstmt.setInt(5, stats.getKills());
            pstmt.setInt(6, stats.getDeaths());
            pstmt.setString(7, stats.getNameColor());
            pstmt.setString(8, stats.getMessageColor());
            pstmt.setInt(9, stats.isMuted() ? 1 : 0);
            pstmt.setInt(10, stats.isPosLocked() ? 1 : 0);
            pstmt.setString(11, stats.getLockedWorld());
            pstmt.setDouble(12, stats.getLockedX());
            pstmt.setDouble(13, stats.getLockedY());
            pstmt.setDouble(14, stats.getLockedZ());
            pstmt.setString(15, stats.getTitle());
            pstmt.setInt(16, stats.isTitleLocked() ? 1 : 0);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("保存玩家数据失败: " + stats.getPlayerName() + " - " + e.getMessage());
            throw new DatabaseAccessException("保存玩家数据失败: " + stats.getPlayerName(), e);
        }
    }

    @Override
    public PlayerStatsData loadPlayerStats(UUID playerId, String playerName) {
        String sql = "SELECT * FROM player_stats WHERE player_uuid = ?;";

        try (PreparedStatement pstmt = requireConnection().prepareStatement(sql)) {
            pstmt.setString(1, playerId.toString());
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return extractPlayerStats(rs, playerId, playerName);
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("加载玩家数据失败: " + playerName + " - " + e.getMessage());
            throw new DatabaseAccessException("加载玩家数据失败: " + playerName, e);
        }

        return null;
    }

    private PlayerStatsData loadOrCreatePlayerStats(UUID playerId, String playerName) {
        PlayerStatsData stats = loadPlayerStats(playerId, playerName);
        return stats != null ? stats : new PlayerStatsData(playerId, playerName);
    }

    private PlayerStatsData extractPlayerStats(ResultSet rs, UUID playerId, String playerName) throws SQLException {
        PlayerStatsData stats = new PlayerStatsData(playerId, playerName);
        stats.setPlayTime(rs.getLong("play_time"));
        stats.setLastLoginTime(rs.getLong("last_login_time"));
        stats.setKills(rs.getInt("kills"));
        stats.setDeaths(rs.getInt("deaths"));
        stats.setNameColor(rs.getString("name_color"));
        stats.setMessageColor(rs.getString("message_color"));
        stats.setMuted(rs.getInt("is_muted") == 1);
        stats.setPosLocked(rs.getInt("is_pos_locked") == 1);
        stats.setLockedWorld(rs.getString("locked_world"));
        stats.setLockedX(rs.getDouble("locked_x"));
        stats.setLockedY(rs.getDouble("locked_y"));
        stats.setLockedZ(rs.getDouble("locked_z"));
        stats.setTitle(rs.getString("title"));
        try {
            stats.setTitleLocked(rs.getInt("title_locked") == 1);
        } catch (SQLException e) {
            stats.setTitleLocked(false);
        }
        return stats;
    }

    @Override
    public boolean updatePlayerStat(UUID playerId, String playerName, String field, long value) {
        PlayerStatsData stats = loadOrCreatePlayerStats(playerId, playerName);
        switch (field.toLowerCase()) {
            case "playtime": case "time": stats.setPlayTime(value); break;
            case "kills": case "kill": stats.setKills((int) value); break;
            case "deaths": case "death": stats.setDeaths((int) value); break;
            default: return false;
        }
        savePlayerStats(stats);
        return true;
    }

    @Override
    public boolean setPlayerChatColor(UUID playerId, String playerName, String nameColor, String messageColor) {
        PlayerStatsData stats = loadOrCreatePlayerStats(playerId, playerName);
        if (nameColor != null) stats.setNameColor(nameColor);
        if (messageColor != null) stats.setMessageColor(messageColor);
        savePlayerStats(stats);
        return true;
    }

    @Override
    public boolean mutePlayer(UUID playerId, String playerName) {
        PlayerStatsData stats = loadOrCreatePlayerStats(playerId, playerName);
        stats.setMuted(true);
        savePlayerStats(stats);
        return true;
    }

    @Override
    public boolean unmutePlayer(UUID playerId, String playerName) {
        PlayerStatsData stats = loadOrCreatePlayerStats(playerId, playerName);
        stats.setMuted(false);
        savePlayerStats(stats);
        return true;
    }

    @Override
    public boolean isPlayerMuted(UUID playerId) {
        String sql = "SELECT is_muted FROM player_stats WHERE player_uuid = ?;";
        try (PreparedStatement pstmt = requireConnection().prepareStatement(sql)) {
            pstmt.setString(1, playerId.toString());
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("is_muted") == 1;
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("查询禁言状态失败: " + e.getMessage());
            throw new DatabaseAccessException("查询禁言状态失败", e);
        }
        return false;
    }

    @Override
    public boolean setPlayerTitle(UUID playerId, String playerName, String title) {
        PlayerStatsData stats = loadOrCreatePlayerStats(playerId, playerName);
        stats.setTitle(title);
        savePlayerStats(stats);
        return true;
    }

    @Override
    public boolean lockPlayerTitle(UUID playerId, String playerName) {
        PlayerStatsData stats = loadOrCreatePlayerStats(playerId, playerName);
        stats.setTitleLocked(true);
        savePlayerStats(stats);
        return true;
    }

    @Override
    public boolean unlockPlayerTitle(UUID playerId, String playerName) {
        PlayerStatsData stats = loadOrCreatePlayerStats(playerId, playerName);
        stats.setTitleLocked(false);
        savePlayerStats(stats);
        return true;
    }

    @Override
    public boolean isPlayerTitleLocked(UUID playerId) {
        String sql = "SELECT title_locked FROM player_stats WHERE player_uuid = ?;";
        try (PreparedStatement pstmt = requireConnection().prepareStatement(sql)) {
            pstmt.setString(1, playerId.toString());
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("title_locked") == 1;
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("查询称号锁定状态失败: " + e.getMessage());
            throw new DatabaseAccessException("查询称号锁定状态失败", e);
        }
        return false;
    }

    @Override
    public String getPlayerTitle(UUID playerId) {
        String sql = "SELECT title FROM player_stats WHERE player_uuid = ?;";
        try (PreparedStatement pstmt = requireConnection().prepareStatement(sql)) {
            pstmt.setString(1, playerId.toString());
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("title");
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("查询称号失败: " + e.getMessage());
            throw new DatabaseAccessException("查询称号失败", e);
        }
        return "";
    }

    @Override
    public List<Map<String, Object>> getAllPlayers() {
        List<Map<String, Object>> players = new ArrayList<>();
        String sql = "SELECT player_uuid, player_name, ip_address, first_ip, first_login_time, last_login_time, login_count FROM player_ips ORDER BY first_login_time DESC;";

        try (PreparedStatement pstmt = requireConnection().prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> player = new HashMap<>();
                player.put("uuid", rs.getString("player_uuid"));
                player.put("name", rs.getString("player_name"));
                player.put("ip", rs.getString("ip_address"));
                player.put("first_ip", rs.getString("first_ip"));
                player.put("first_login_time", rs.getLong("first_login_time"));
                player.put("last_login_time", rs.getLong("last_login_time"));
                player.put("login_count", rs.getInt("login_count"));
                players.add(player);
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("查询所有玩家列表失败: " + e.getMessage());
        }
        return players;
    }

    @Override
    public Map<String, Object> getPlayerIpInfo(String playerName) {
        String sql = "SELECT * FROM player_ips WHERE player_name = ?;";
        try (PreparedStatement pstmt = requireConnection().prepareStatement(sql)) {
            pstmt.setString(1, playerName);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    Map<String, Object> info = new HashMap<>();
                    info.put("uuid", rs.getString("player_uuid"));
                    info.put("name", rs.getString("player_name"));
                    info.put("ip", rs.getString("ip_address"));
                    info.put("first_ip", rs.getString("first_ip"));
                    info.put("first_login_time", rs.getLong("first_login_time"));
                    info.put("last_login_time", rs.getLong("last_login_time"));
                    info.put("login_count", rs.getInt("login_count"));
                    return info;
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("查询玩家IP信息失败: " + playerName + " - " + e.getMessage());
        }
        return null;
    }

    @Override
    public List<Map<String, Object>> getAllStatsPlayers() {
        List<Map<String, Object>> players = new ArrayList<>();
        String sql = """
            SELECT s.player_uuid, s.player_name, s.play_time, s.last_login_time, s.kills, s.deaths,
                   s.name_color, s.message_color, s.is_muted,
                   i.ip_address, i.first_ip, i.first_login_time AS ip_first_login, i.last_login_time AS ip_last_login, i.login_count
            FROM player_stats s
            LEFT JOIN player_ips i ON s.player_uuid = i.player_uuid
            ORDER BY s.created_at DESC;
            """;

        try (PreparedStatement pstmt = requireConnection().prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> player = new HashMap<>();
                player.put("uuid", rs.getString("player_uuid"));
                player.put("name", rs.getString("player_name"));
                player.put("play_time", rs.getLong("play_time"));
                player.put("last_login_time", rs.getLong("last_login_time"));
                player.put("kills", rs.getInt("kills"));
                player.put("deaths", rs.getInt("deaths"));
                player.put("name_color", rs.getString("name_color"));
                player.put("message_color", rs.getString("message_color"));
                player.put("is_muted", rs.getInt("is_muted") == 1);
                player.put("ip", rs.getString("ip_address"));
                player.put("first_ip", rs.getString("first_ip"));
                player.put("ip_first_login", rs.getLong("ip_first_login"));
                player.put("ip_last_login", rs.getLong("ip_last_login"));
                player.put("login_count", rs.getInt("login_count"));
                players.add(player);
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("查询所有统计玩家列表失败: " + e.getMessage());
        }
        return players;
    }

    @Override
    public List<PlayerStatsData> exportAllPlayerStats() {
        List<PlayerStatsData> list = new ArrayList<>();
        String sql = "SELECT * FROM player_stats;";

        try (PreparedStatement pstmt = requireConnection().prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            while (rs.next()) {
                UUID uuid = UUID.fromString(rs.getString("player_uuid"));
                String name = rs.getString("player_name");
                PlayerStatsData stats = extractPlayerStats(rs, uuid, name);
                list.add(stats);
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("导出玩家数据失败: " + e.getMessage());
            throw new DatabaseAccessException("导出玩家数据失败", e);
        }
        return list;
    }

    @Override
    public int importPlayerStats(List<PlayerStatsData> statsList) {
        int count = 0;
        for (PlayerStatsData stats : statsList) {
            try {
                savePlayerStats(stats);
                count++;
            } catch (DatabaseAccessException e) {
                plugin.getLogger().severe("导入玩家数据失败: " + stats.getPlayerName() + " - " + e.getMessage());
            }
        }
        return count;
    }

    @Override
    public boolean deletePlayerStats(UUID playerId) {
        String deleteStats = "DELETE FROM player_stats WHERE player_uuid = ?;";
        String deleteIps = "DELETE FROM player_ips WHERE player_uuid = ?;";

        try {
            try (PreparedStatement pstmt = requireConnection().prepareStatement(deleteStats)) {
                pstmt.setString(1, playerId.toString());
                pstmt.executeUpdate();
            }
            try (PreparedStatement pstmt = requireConnection().prepareStatement(deleteIps)) {
                pstmt.setString(1, playerId.toString());
                pstmt.executeUpdate();
            }
            return true;
        } catch (SQLException e) {
            plugin.getLogger().severe("删除玩家数据失败: " + playerId + " - " + e.getMessage());
            return false;
        }
    }
}
