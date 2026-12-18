package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;

import java.util.List;

/**
 * /orcak set <玩家名> <字段> <值> - 手动修改玩家统计数据
 */
public class SetCommand implements SubCommand {

    @Override
    public String name() {
        return "set";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.set")) {
            context.sendNoPermission(sender);
            return true;
        }

        if (args.length < 4) {
            sender.sendMessage("§c用法: /orcak set <玩家名> <字段> <值>");
            sender.sendMessage("§7字段可选: playtime, kills, deaths");
            return true;
        }

        String playerName = args[1];
        String field = args[2];

        long value;
        try {
            value = Long.parseLong(args[3]);
        } catch (NumberFormatException e) {
            sender.sendMessage("§c数值格式不正确。");
            return true;
        }

        OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerName);
        if (!offlinePlayer.hasPlayedBefore()) {
            sender.sendMessage("§c未找到玩家：" + playerName);
            return true;
        }

        boolean success = context.getDatabaseManager()
            .updatePlayerStat(offlinePlayer.getUniqueId(), playerName, field, value);
        if (success) {
            sender.sendMessage("§a已成功修改 " + playerName + " 的 " + field + " 为 " + value);
        } else {
            sender.sendMessage("§c未知的字段：" + field);
        }
        return true;
    }

    @Override
    public List<String> tabComplete(CommandContext context, CommandSender sender, String[] args) {
        if (args.length == 2) {
            return context.onlinePlayerNames(args[1]);
        }
        if (args.length == 3) {
            return context.filter(CommandContext.mutableList("playtime", "kills", "deaths"), args[2]);
        }
        return List.of();
    }
}
