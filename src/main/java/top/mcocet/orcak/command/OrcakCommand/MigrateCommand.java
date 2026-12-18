package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import top.mcocet.orcak.database.Database;
import top.mcocet.orcak.database.DatabaseFactory;
import top.mcocet.orcak.database.PlayerStatsData;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * /orcak migrate <sqlite|mysql> - SQLite 与 MySQL 之间的数据迁移
 */
public class MigrateCommand implements SubCommand {

    @Override
    public String name() {
        return "migrate";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.migrate")) {
            context.sendNoPermission(sender);
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak migrate <sqlite|mysql>");
            sender.sendMessage("§7将当前数据库数据迁移到目标数据库类型");
            sender.sendMessage("§7示例: /orcak migrate mysql - 从SQLite迁移到MySQL");
            sender.sendMessage("§7示例: /orcak migrate sqlite - 从MySQL迁移到SQLite");
            return true;
        }

        String targetType = args[1].toLowerCase();
        if (!targetType.equals("sqlite") && !targetType.equals("mysql")) {
            sender.sendMessage("§c不支持的数据库类型: " + targetType);
            sender.sendMessage("§7用法: /orcak migrate <sqlite|mysql>");
            return true;
        }
        String currentType = context.getDatabaseManager().getDatabaseType();
        if (targetType.equalsIgnoreCase(currentType)) {
            sender.sendMessage("§c目标数据库类型与当前类型相同，无需迁移！");
            return true;
        }

        sender.sendMessage("§e正在准备数据库迁移...");
        sender.sendMessage("§7当前数据库: §f" + currentType);
        sender.sendMessage("§7目标数据库: §f" + targetType);

        Map<String, Object> dbConfig = new HashMap<>();
        if (targetType.equals("mysql")) {
            FileConfiguration config = context.getPlugin().getConfigManager().getConfig();
            dbConfig.put("host", config.getString("database.mysql.host", "localhost"));
            dbConfig.put("port", config.getInt("database.mysql.port", 3306));
            dbConfig.put("database", config.getString("database.mysql.database", "orcak"));
            dbConfig.put("username", config.getString("database.mysql.username", "root"));
            dbConfig.put("password", config.getString("database.mysql.password", ""));
            dbConfig.put("use-ssl", config.getBoolean("database.mysql.use-ssl", false));
        }

        if (context.getPlugin().isFolia()) {
            Bukkit.getAsyncScheduler().runNow(context.getPlugin(), task -> performMigration(context, sender, targetType, dbConfig));
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(context.getPlugin(), () -> performMigration(context, sender, targetType, dbConfig));
        }
        return true;
    }

    private void performMigration(CommandContext context, CommandSender sender, String targetType, Map<String, Object> dbConfig) {
        Database targetDatabase = null;
        try {
            targetDatabase = DatabaseFactory.createDatabase(context.getPlugin(), targetType, dbConfig);
            if (!targetDatabase.isHealthy()) {
                throw new IllegalStateException("目标数据库连接失败，请检查配置");
            }

            context.runForSender(sender, () -> sender.sendMessage("§e正在导出当前数据库数据..."));
            List<PlayerStatsData> allData = context.getDatabaseManager().exportAllPlayerStats();

            context.runForSender(sender, () -> {
                sender.sendMessage("§a已导出 §f" + allData.size() + " §a条玩家数据");
                sender.sendMessage("§e正在导入到目标数据库...");
            });

            int imported = targetDatabase.importPlayerStats(allData);
            if (imported != allData.size()) {
                throw new IllegalStateException("仅成功导入 " + imported + "/" + allData.size() + " 条数据，请勿切换数据库");
            }

            context.runForSender(sender, () -> {
                sender.sendMessage("§a数据库迁移完成！");
                sender.sendMessage("§a成功迁移 §f" + imported + " §a条玩家数据");
                sender.sendMessage("§7请修改配置文件中的 database.type 为 §f" + targetType + " §7并重启服务器以使用新数据库");
            });

            context.getPlugin().getLogger().info("数据库迁移完成: " + context.getDatabaseManager().getDatabaseType()
                + " -> " + targetType + ", 共迁移 " + imported + " 条数据");
        } catch (Exception e) {
            context.runForSender(sender, () -> sender.sendMessage("§c数据库迁移失败: " + e.getMessage()));
            context.getPlugin().getLogger().severe("数据库迁移失败: " + e.getMessage());
        } finally {
            if (targetDatabase != null) {
                targetDatabase.close();
            }
        }
    }

    @Override
    public List<String> tabComplete(CommandContext context, CommandSender sender, String[] args) {
        if (args.length == 2) {
            return context.filter(CommandContext.mutableList("sqlite", "mysql"), args[1]);
        }
        return List.of();
    }
}
