package top.mcocet.orcak.database;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * SQLite 数据库实现
 */
public class SQLiteDatabase extends AbstractSqlDatabase {

    @Override
    public void initialize(JavaPlugin plugin) {
        File dataFolder = plugin.getDataFolder();
        if (!dataFolder.exists()) {
            dataFolder.mkdirs();
        }
        super.initialize(plugin);
    }

    @Override
    protected Connection openConnection() throws SQLException {
        File dbFile = new File(plugin.getDataFolder(), "players.db");
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("未找到 SQLite JDBC 驱动", e);
        }
        return DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
    }

    @Override
    protected boolean isConnectionValid(Connection conn) throws SQLException {
        return conn != null && !conn.isClosed();
    }

    @Override
    protected void onConnectionOpened(Connection connection) throws SQLException {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute("PRAGMA journal_mode=WAL;");
            stmt.execute("PRAGMA foreign_keys=ON;");
        }
    }

    @Override
    protected void createSchema(Connection connection) throws SQLException {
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
                is_gamemode_locked INTEGER DEFAULT 0,
                locked_gamemode TEXT DEFAULT '',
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

        try (Statement stmt = connection.createStatement()) {
            stmt.execute(createStatsTable);
            stmt.execute(createIpTable);
        }
    }

    @Override
    protected String[] migrationStatements() {
        return new String[] {
            "ALTER TABLE player_stats ADD COLUMN name_color TEXT DEFAULT '&f';",
            "ALTER TABLE player_stats ADD COLUMN message_color TEXT DEFAULT '&7';",
            "ALTER TABLE player_stats ADD COLUMN is_muted INTEGER DEFAULT 0;",
            "ALTER TABLE player_stats ADD COLUMN is_pos_locked INTEGER DEFAULT 0;",
            "ALTER TABLE player_stats ADD COLUMN locked_world TEXT DEFAULT '';",
            "ALTER TABLE player_stats ADD COLUMN locked_x REAL DEFAULT 0.0;",
            "ALTER TABLE player_stats ADD COLUMN locked_y REAL DEFAULT 0.0;",
            "ALTER TABLE player_stats ADD COLUMN locked_z REAL DEFAULT 0.0;",
            "ALTER TABLE player_stats ADD COLUMN title TEXT DEFAULT '';",
            "ALTER TABLE player_stats ADD COLUMN title_locked INTEGER DEFAULT 0;",
            "ALTER TABLE player_stats ADD COLUMN is_gamemode_locked INTEGER DEFAULT 0;",
            "ALTER TABLE player_stats ADD COLUMN locked_gamemode TEXT DEFAULT '';"
        };
    }

    @Override
    protected String getSavePlayerStatsSql() {
        return """
            INSERT INTO player_stats (player_uuid, player_name, play_time, last_login_time, kills, deaths, name_color, message_color, is_muted, is_pos_locked, locked_world, locked_x, locked_y, locked_z, title, title_locked, is_gamemode_locked, locked_gamemode, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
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
                is_gamemode_locked = excluded.is_gamemode_locked,
                locked_gamemode = excluded.locked_gamemode,
                updated_at = CURRENT_TIMESTAMP;
            """;
    }

    @Override
    public String getType() {
        return "SQLite";
    }
}
