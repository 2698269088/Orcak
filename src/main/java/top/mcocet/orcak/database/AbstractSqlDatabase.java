package top.mcocet.orcak.database;

import org.bukkit.plugin.java.JavaPlugin;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLRecoverableException;
import java.sql.SQLTransientConnectionException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * JDBC 数据库公共实现，SQLite 与 MySQL 共用全部 CRUD 逻辑，
 * 仅在建表、列迁移和 upsert 语句上由子类提供方言差异。
 *
 * 连接稳定性策略：
 * 1. 每次取连接时先校验连接有效性，失效则立即重建；
 * 2. 执行 SQL 遇到连接类异常时丢弃旧连接、重建并重试；
 * 3. 由 DatabaseManager 定时心跳，避免连接因 MySQL wait_timeout 空转被服务端断开。
 */
public abstract class AbstractSqlDatabase implements Database {

    private static final int MAX_ATTEMPTS = 3;
    private static final long RETRY_DELAY_MILLIS = 200L;
    private static final int VALIDATION_TIMEOUT_SECONDS = 3;

    protected JavaPlugin plugin;
    private Connection connection;

    @FunctionalInterface
    private interface SqlWork<T> {
        T execute(Connection connection) throws SQLException;
    }

    protected abstract Connection openConnection() throws SQLException;

    protected void onConnectionOpened(Connection connection) throws SQLException {
    }

    protected abstract void createSchema(Connection connection) throws SQLException;

    protected abstract String[] migrationStatements();

    protected abstract String getSavePlayerStatsSql();

    /**
     * 判断连接当前是否可用，SQLite 与 MySQL 可按驱动能力覆盖
     */
    protected boolean isConnectionValid(Connection conn) throws SQLException {
        return conn != null && !conn.isClosed() && conn.isValid(VALIDATION_TIMEOUT_SECONDS);
    }

    @Override
    public synchronized void initialize(JavaPlugin plugin) {
        this.plugin = plugin;
        try {
            connection = openConnection();
            onConnectionOpened(connection);
            createSchema(connection);
            migrateColumns();
            plugin.getLogger().info(getType() + "数据库初始化成功！");
        } catch (Exception e) {
            plugin.getLogger().severe(getType() + "数据库初始化失败: " + e.getMessage());
            e.printStackTrace();
            close();
            throw new DatabaseAccessException(getType() + "数据库初始化失败", e);
        }
    }

    private void migrateColumns() {
        for (String sql : migrationStatements()) {
            try (Statement stmt = requireConnection().createStatement()) {
                stmt.execute(sql);
            } catch (SQLException e) {
                // 列已存在，忽略错误，保证旧库幂等升级
            }
        }
    }

    @Override
    public synchronized Connection getConnection() {
        try {
            if (connection == null || connection.isClosed() || !isConnectionValid(connection)) {
                closeConnectionQuietly();
                connection = openConnection();
                onConnectionOpened(connection);
            }
            return connection;
        } catch (SQLException e) {
            plugin.getLogger().severe("获取" + getType() + "数据库连接失败: " + e.getMessage());
            closeConnectionQuietly();
            return null;
        }
    }

    protected Connection requireConnection() {
        Connection current = getConnection();
        if (current == null) {
            throw new DatabaseAccessException(getType() + " 数据库连接不可用");
        }
        return current;
    }

    private void closeConnectionQuietly() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException ignored) {
        } finally {
            connection = null;
        }
    }

    /**
     * 丢弃已经失效的连接，下次调用 getConnection 时重建
     */
    private synchronized void resetConnection(Connection failedConnection) {
        try {
            if (failedConnection != null && !failedConnection.isClosed()) {
                failedConnection.close();
            }
        } catch (SQLException ignored) {
        }
        if (connection == failedConnection) {
            connection = null;
        }
    }

    private static boolean isConnectionError(SQLException e) {
        if (e instanceof SQLNonTransientConnectionException
            || e instanceof SQLTransientConnectionException
            || e instanceof SQLRecoverableException) {
            return true;
        }
        String state = e.getSQLState();
        if (state != null && (state.startsWith("08") || state.startsWith("57"))) {
            return true;
        }
        String message = e.getMessage();
        if (message != null) {
            String lower = message.toLowerCase();
            return lower.contains("communications")
                || lower.contains("connection")
                || lower.contains("wait_timeout")
                || lower.contains("gone away")
                || lower.contains("no operations allowed");
        }
        return false;
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 带连接校验与断线重试的 SQL 执行封装；最终失败时记录日志并抛出 DatabaseAccessException
     */
    private <T> T execute(String action, SqlWork<T> work) {
        SQLException lastError = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            Connection conn = null;
            try {
                conn = requireConnection();
                return work.execute(conn);
            } catch (SQLException e) {
                lastError = e;
                if (attempt < MAX_ATTEMPTS && isConnectionError(e)) {
                    plugin.getLogger().warning("数据库操作[" + action + "]遇到连接错误，正在重建连接并重试 ("
                        + attempt + "/" + (MAX_ATTEMPTS - 1) + "): " + e.getMessage());
                    resetConnection(conn);
                    sleepQuietly(RETRY_DELAY_MILLIS * attempt);
                    continue;
                }
                break;
            } catch (DatabaseAccessException e) {
                // getConnection 重建连接失败（数据库暂时不可用）
                lastError = null;
                if (attempt < MAX_ATTEMPTS) {
                    sleepQuietly(RETRY_DELAY_MILLIS * attempt);
                    continue;
                }
                throw e;
            }
        }

        String message = action + "失败" + (lastError != null && lastError.getMessage() != null
            ? ": " + lastError.getMessage() : "");
        if (plugin != null) {
            plugin.getLogger().severe(message);
        }
        throw new DatabaseAccessException(message, lastError);
    }

    @Override
    public synchronized void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
                if (plugin != null) {
                    plugin.getLogger().info(getType() + "数据库连接已关闭");
                }
            }
        } catch (SQLException e) {
            if (plugin != null) {
                plugin.getLogger().severe("关闭" + getType() + "数据库连接失败: " + e.getMessage());
            }
        } finally {
            connection = null;
        }
    }

    @Override
    public synchronized boolean isHealthy() {
        try {
            return connection != null && isConnectionValid(connection);
        } catch (SQLException e) {
            return false;
        }
    }

    @Override
    public synchronized boolean ping() {
        try {
            execute("数据库连接检测", conn -> {
                try (Statement stmt = conn.createStatement()) {
                    stmt.execute("SELECT 1");
                }
                return true;
            });
            return true;
        } catch (DatabaseAccessException e) {
            return false;
        }
    }

    @Override
    public synchronized void savePlayerStats(PlayerStatsData stats) {
        execute("保存玩家数据: " + stats.getPlayerName(), conn -> {
            try (PreparedStatement pstmt = conn.prepareStatement(getSavePlayerStatsSql())) {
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
                pstmt.setInt(17, stats.isGameModeLocked() ? 1 : 0);
                pstmt.setString(18, stats.getLockedGameMode());
                pstmt.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public synchronized PlayerStatsData loadPlayerStats(UUID playerId, String playerName) {
        String sql = "SELECT * FROM player_stats WHERE player_uuid = ?;";
        return execute("加载玩家数据: " + playerName, conn -> {
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, playerId.toString());
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        String storedName = rs.getString("player_name");
                        return extractPlayerStats(rs, playerId, storedName != null ? storedName : playerName);
                    }
                }
            }
            return null;
        });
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
        stats.setTitleLocked(rs.getInt("title_locked") == 1);
        stats.setGameModeLocked(rs.getInt("is_gamemode_locked") == 1);
        stats.setLockedGameMode(rs.getString("locked_gamemode"));
        return stats;
    }

    @Override
    public synchronized List<Map<String, Object>> getAllPlayers() {
        List<Map<String, Object>> players = new ArrayList<>();
        String sql = "SELECT player_uuid, player_name, ip_address, first_ip, first_login_time, last_login_time, login_count FROM player_ips ORDER BY first_login_time DESC;";
        try {
            return execute("查询所有玩家列表", conn -> {
                List<Map<String, Object>> result = new ArrayList<>();
                try (PreparedStatement pstmt = conn.prepareStatement(sql);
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
                        result.add(player);
                    }
                }
                return result;
            });
        } catch (DatabaseAccessException e) {
            return players;
        }
    }

    @Override
    public synchronized Map<String, Object> getPlayerIpInfo(String playerName) {
        String sql = "SELECT * FROM player_ips WHERE player_name = ?;";
        try {
            return execute("查询玩家IP信息: " + playerName, conn -> {
                try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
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
                }
                return null;
            });
        } catch (DatabaseAccessException e) {
            return null;
        }
    }

    @Override
    public synchronized List<Map<String, Object>> getAllStatsPlayers() {
        String sql = """
            SELECT s.player_uuid, s.player_name, s.play_time, s.last_login_time, s.kills, s.deaths,
                   s.name_color, s.message_color, s.is_muted,
                   i.ip_address, i.first_ip, i.first_login_time AS ip_first_login, i.last_login_time AS ip_last_login, i.login_count
            FROM player_stats s
            LEFT JOIN player_ips i ON s.player_uuid = i.player_uuid
            ORDER BY s.created_at DESC;
            """;
        try {
            return execute("查询所有统计玩家列表", conn -> {
                List<Map<String, Object>> players = new ArrayList<>();
                try (PreparedStatement pstmt = conn.prepareStatement(sql);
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
                }
                return players;
            });
        } catch (DatabaseAccessException e) {
            return new ArrayList<>();
        }
    }

    @Override
    public synchronized List<PlayerStatsData> exportAllPlayerStats() {
        String sql = "SELECT * FROM player_stats;";
        return execute("导出玩家数据", conn -> {
            List<PlayerStatsData> list = new ArrayList<>();
            try (PreparedStatement pstmt = conn.prepareStatement(sql);
                 ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    UUID uuid = UUID.fromString(rs.getString("player_uuid"));
                    String name = rs.getString("player_name");
                    list.add(extractPlayerStats(rs, uuid, name));
                }
            }
            return list;
        });
    }

    @Override
    public synchronized int importPlayerStats(List<PlayerStatsData> statsList) {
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
    public synchronized boolean deletePlayerStats(UUID playerId) {
        String deleteStats = "DELETE FROM player_stats WHERE player_uuid = ?;";
        String deleteIps = "DELETE FROM player_ips WHERE player_uuid = ?;";
        try {
            return execute("删除玩家数据: " + playerId, conn -> {
                try (PreparedStatement pstmt = conn.prepareStatement(deleteStats)) {
                    pstmt.setString(1, playerId.toString());
                    pstmt.executeUpdate();
                }
                try (PreparedStatement pstmt = conn.prepareStatement(deleteIps)) {
                    pstmt.setString(1, playerId.toString());
                    pstmt.executeUpdate();
                }
                return true;
            });
        } catch (DatabaseAccessException e) {
            return false;
        }
    }

    @Override
    public synchronized boolean isPlayerRegistered(String playerUuid) {
        try {
            return execute("查询玩家注册状态", conn -> {
                try (PreparedStatement pstmt = conn.prepareStatement("SELECT 1 FROM player_ips WHERE player_uuid = ?;")) {
                    pstmt.setString(1, playerUuid);
                    try (ResultSet rs = pstmt.executeQuery()) {
                        return rs.next();
                    }
                }
            });
        } catch (DatabaseAccessException e) {
            return false;
        }
    }

    @Override
    public synchronized int getRegistrationCountByIp(String ip) {
        try {
            return execute("查询IP注册数量", conn -> {
                try (PreparedStatement pstmt = conn.prepareStatement("SELECT COUNT(*) AS count FROM player_ips WHERE first_ip = ?;")) {
                    pstmt.setString(1, ip);
                    try (ResultSet rs = pstmt.executeQuery()) {
                        if (rs.next()) {
                            return rs.getInt("count");
                        }
                    }
                }
                return 0;
            });
        } catch (DatabaseAccessException e) {
            return 0;
        }
    }

    @Override
    public synchronized void updatePlayerIpRecord(String playerUuid, String playerName, String ip) {
        execute("更新玩家IP记录: " + playerName, conn -> {
            long currentTime = System.currentTimeMillis();
            String existingFirstIp = null;
            boolean recordExists = false;

            try (PreparedStatement pstmt = conn.prepareStatement("SELECT first_ip FROM player_ips WHERE player_uuid = ?;")) {
                pstmt.setString(1, playerUuid);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        recordExists = true;
                        existingFirstIp = rs.getString("first_ip");
                    }
                }
            }

            if (!recordExists) {
                String insertSql = """
                    INSERT INTO player_ips (player_uuid, player_name, ip_address, first_ip, first_login_time, last_login_time, login_count)
                    VALUES (?, ?, ?, ?, ?, ?, 1);
                    """;
                try (PreparedStatement pstmt = conn.prepareStatement(insertSql)) {
                    pstmt.setString(1, playerUuid);
                    pstmt.setString(2, playerName);
                    pstmt.setString(3, ip);
                    pstmt.setString(4, ip);
                    pstmt.setLong(5, currentTime);
                    pstmt.setLong(6, currentTime);
                    pstmt.executeUpdate();
                }
            } else if (existingFirstIp == null || existingFirstIp.isEmpty()) {
                String updateSql = """
                    UPDATE player_ips
                    SET player_name = ?, ip_address = ?, first_ip = ?, last_login_time = ?, login_count = login_count + 1
                    WHERE player_uuid = ?;
                    """;
                try (PreparedStatement pstmt = conn.prepareStatement(updateSql)) {
                    pstmt.setString(1, playerName);
                    pstmt.setString(2, ip);
                    pstmt.setString(3, ip);
                    pstmt.setLong(4, currentTime);
                    pstmt.setString(5, playerUuid);
                    pstmt.executeUpdate();
                }
            } else {
                String updateSql = """
                    UPDATE player_ips
                    SET player_name = ?, ip_address = ?, last_login_time = ?, login_count = login_count + 1
                    WHERE player_uuid = ?;
                    """;
                try (PreparedStatement pstmt = conn.prepareStatement(updateSql)) {
                    pstmt.setString(1, playerName);
                    pstmt.setString(2, ip);
                    pstmt.setLong(3, currentTime);
                    pstmt.setString(4, playerUuid);
                    pstmt.executeUpdate();
                }
            }
            return null;
        });
    }
}
