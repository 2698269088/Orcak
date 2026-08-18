package top.mcocet.orcak.database;

import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 数据库工厂类
 * 负责创建和管理数据库实例
 */
public class DatabaseFactory {

    /**
     * 创建数据库实例
     * @param plugin 插件实例
     * @param type 数据库类型 (sqlite 或 mysql)
     * @param config 数据库配置参数
     * @return Database 实例
     */
    public static Database createDatabase(JavaPlugin plugin, String type, Map<String, Object> config) {
        Database database;

        if (type.equalsIgnoreCase("mysql")) {
            String host = (String) config.getOrDefault("host", "localhost");
            int port = ((Number) config.getOrDefault("port", 3306)).intValue();
            String databaseName = (String) config.getOrDefault("database", "orcak");
            String username = (String) config.getOrDefault("username", "root");
            String password = (String) config.getOrDefault("password", "");
            boolean useSSL = (Boolean) config.getOrDefault("use-ssl", false);

            database = new MySQLDatabase(host, port, databaseName, username, password, useSSL);
            plugin.getLogger().info("使用 MySQL 数据库: " + host + ":" + port + "/" + databaseName);
        } else {
            database = new SQLiteDatabase();
            plugin.getLogger().info("使用 SQLite 数据库");
        }

        database.initialize(plugin);
        return database;
    }

    /**
     * 执行数据库迁移
     * @param source 源数据库
     * @param target 目标数据库
     * @return 迁移的玩家数量
     */
    public static int migrate(Database source, Database target) {
        if (!source.isHealthy()) {
            throw new IllegalStateException("源数据库连接异常");
        }
        if (!target.isHealthy()) {
            throw new IllegalStateException("目标数据库连接异常");
        }

        List<PlayerStatsData> allStats = source.exportAllPlayerStats();
        int imported = target.importPlayerStats(allStats);
        return imported;
    }
}
