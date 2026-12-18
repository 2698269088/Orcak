package top.mcocet.orcak.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * MySQL 数据库实现
 */
public class MySQLDatabase extends AbstractSqlDatabase {

    private final String host;
    private final int port;
    private final String database;
    private final String username;
    private final String password;
    private final boolean useSSL;

    public MySQLDatabase(String host, int port, String database, String username, String password, boolean useSSL) {
        this.host = host;
        this.port = port;
        this.database = database;
        this.username = username;
        this.password = password;
        this.useSSL = useSSL;
    }

    @Override
    protected Connection openConnection() throws SQLException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("未找到 MySQL JDBC 驱动", e);
        }
        String url = String.format("jdbc:mysql://%s:%d/%s?useSSL=%b&serverTimezone=UTC&allowPublicKeyRetrieval=true&connectTimeout=10000",
                host, port, database, useSSL);
        return DriverManager.getConnection(url, username, password);
    }

    @Override
    protected void createSchema(Connection connection) throws SQLException {
        String createStatsTable = """
            CREATE TABLE IF NOT EXISTS player_stats (
                player_uuid VARCHAR(36) PRIMARY KEY,
                player_name VARCHAR(50) NOT NULL,
                play_time BIGINT DEFAULT 0,
                last_login_time BIGINT DEFAULT 0,
                kills INT DEFAULT 0,
                deaths INT DEFAULT 0,
                name_color VARCHAR(10) DEFAULT '&f',
                message_color VARCHAR(10) DEFAULT '&7',
                is_muted TINYINT DEFAULT 0,
                is_pos_locked TINYINT DEFAULT 0,
                locked_world VARCHAR(100) DEFAULT '',
                locked_x DOUBLE DEFAULT 0.0,
                locked_y DOUBLE DEFAULT 0.0,
                locked_z DOUBLE DEFAULT 0.0,
                title VARCHAR(100) DEFAULT '',
                title_locked TINYINT DEFAULT 0,
                is_gamemode_locked TINYINT DEFAULT 0,
                locked_gamemode VARCHAR(20) DEFAULT '',
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
            """;

        String createIpTable = """
            CREATE TABLE IF NOT EXISTS player_ips (
                player_uuid VARCHAR(36) PRIMARY KEY,
                player_name VARCHAR(50) NOT NULL,
                ip_address VARCHAR(50),
                first_ip VARCHAR(50),
                first_login_time BIGINT DEFAULT 0,
                last_login_time BIGINT DEFAULT 0,
                login_count INT DEFAULT 0
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
            """;

        try (Statement stmt = connection.createStatement()) {
            stmt.execute(createStatsTable);
            stmt.execute(createIpTable);
        }
    }

    @Override
    protected String[] migrationStatements() {
        return new String[] {
            "ALTER TABLE player_stats ADD COLUMN name_color VARCHAR(10) DEFAULT '&f';",
            "ALTER TABLE player_stats ADD COLUMN message_color VARCHAR(10) DEFAULT '&7';",
            "ALTER TABLE player_stats ADD COLUMN is_muted TINYINT DEFAULT 0;",
            "ALTER TABLE player_stats ADD COLUMN is_pos_locked TINYINT DEFAULT 0;",
            "ALTER TABLE player_stats ADD COLUMN locked_world VARCHAR(100) DEFAULT '';",
            "ALTER TABLE player_stats ADD COLUMN locked_x DOUBLE DEFAULT 0.0;",
            "ALTER TABLE player_stats ADD COLUMN locked_y DOUBLE DEFAULT 0.0;",
            "ALTER TABLE player_stats ADD COLUMN locked_z DOUBLE DEFAULT 0.0;",
            "ALTER TABLE player_stats ADD COLUMN title VARCHAR(100) DEFAULT '';",
            "ALTER TABLE player_stats ADD COLUMN title_locked TINYINT DEFAULT 0;",
            "ALTER TABLE player_stats ADD COLUMN is_gamemode_locked TINYINT DEFAULT 0;",
            "ALTER TABLE player_stats ADD COLUMN locked_gamemode VARCHAR(20) DEFAULT '';"
        };
    }

    @Override
    protected String getSavePlayerStatsSql() {
        return """
            INSERT INTO player_stats (player_uuid, player_name, play_time, last_login_time, kills, deaths, name_color, message_color, is_muted, is_pos_locked, locked_world, locked_x, locked_y, locked_z, title, title_locked, is_gamemode_locked, locked_gamemode)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
                player_name = VALUES(player_name),
                play_time = VALUES(play_time),
                last_login_time = VALUES(last_login_time),
                kills = VALUES(kills),
                deaths = VALUES(deaths),
                name_color = VALUES(name_color),
                message_color = VALUES(message_color),
                is_muted = VALUES(is_muted),
                is_pos_locked = VALUES(is_pos_locked),
                locked_world = VALUES(locked_world),
                locked_x = VALUES(locked_x),
                locked_y = VALUES(locked_y),
                locked_z = VALUES(locked_z),
                title = VALUES(title),
                title_locked = VALUES(title_locked),
                is_gamemode_locked = VALUES(is_gamemode_locked),
                locked_gamemode = VALUES(locked_gamemode),
                updated_at = CURRENT_TIMESTAMP;
            """;
    }

    @Override
    public String getType() {
        return "MySQL";
    }
}
