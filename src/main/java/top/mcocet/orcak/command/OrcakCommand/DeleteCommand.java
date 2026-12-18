package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;

import java.util.List;

/**
 * /orcak delete <玩家> - 从数据库中删除玩家数据
 */
public class DeleteCommand implements SubCommand {

    @Override
    public String name() {
        return "delete";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.delete")) {
            context.sendNoPermission(sender);
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak delete <玩家>");
            sender.sendMessage("§7从数据库中永久删除指定玩家的所有数据");
            sender.sendMessage("§c警告: 此操作不可恢复！");
            return true;
        }

        String playerName = args[1];
        OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerName);
        if (!offlinePlayer.hasPlayedBefore()) {
            sender.sendMessage("§c未找到玩家：" + playerName);
            return true;
        }

        boolean success = context.getDatabaseManager().deletePlayerStats(offlinePlayer.getUniqueId());
        if (success) {
            sender.sendMessage("§a已成功删除玩家 " + playerName + " 的所有数据！");
            context.getPlugin().getLogger().info("[Delete] " + sender.getName() + " 删除了玩家 " + playerName + " 的数据");
        } else {
            sender.sendMessage("§c删除失败，请查看控制台日志。");
        }
        return true;
    }

    @Override
    public List<String> tabComplete(CommandContext context, CommandSender sender, String[] args) {
        if (args.length == 2) {
            return context.onlinePlayerNames(args[1]);
        }
        return List.of();
    }
}
