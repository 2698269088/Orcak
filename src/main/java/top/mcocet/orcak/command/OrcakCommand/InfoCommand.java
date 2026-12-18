package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import top.mcocet.orcak.util.PlayerStats;

import java.util.List;
import java.util.Map;

/**
 * /orcak info <玩家> - 查询指定玩家的全部信息
 */
public class InfoCommand implements SubCommand {

    @Override
    public String name() {
        return "info";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin")) {
            context.sendNoPermission(sender);
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak info <玩家>");
            return true;
        }

        String playerName = args[1];
        Map<String, Object> ipInfo = context.getDatabaseManager().getPlayerIpInfo(playerName);

        OfflinePlayer offlinePlayer = org.bukkit.Bukkit.getOfflinePlayer(playerName);
        PlayerStats stats = null;
        if (offlinePlayer.hasPlayedBefore()) {
            stats = context.getDatabaseManager().getPlayerStats(offlinePlayer.getUniqueId());
        }

        if (ipInfo == null && stats == null) {
            sender.sendMessage("§c未找到玩家: " + playerName);
            return true;
        }

        sender.sendMessage("§6========== §e玩家信息: §f" + playerName + " §6==========");

        if (ipInfo != null) {
            sender.sendMessage("§7[IP记录]");
            sender.sendMessage("§7  UUID: §f" + ipInfo.get("uuid"));
            sender.sendMessage("§7  注册IP (first_ip): §f" + (ipInfo.get("first_ip") != null ? ipInfo.get("first_ip") : "未知"));
            sender.sendMessage("§7  当前IP: §f" + ipInfo.get("ip"));

            long firstLoginTime = (Long) ipInfo.get("first_login_time");
            long lastLoginTime = (Long) ipInfo.get("last_login_time");
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

            sender.sendMessage("§7  首次登录: §f" + (firstLoginTime > 0 ? sdf.format(new java.util.Date(firstLoginTime)) : "未知"));
            sender.sendMessage("§7  最后登录: §f" + (lastLoginTime > 0 ? sdf.format(new java.util.Date(lastLoginTime)) : "未知"));
            sender.sendMessage("§7  登录次数: §f" + ipInfo.get("login_count"));
        } else {
            sender.sendMessage("§7[IP记录] §c无记录");
        }

        sender.sendMessage("");

        if (stats != null) {
            sender.sendMessage("§7[游戏统计]");
            long playTime = stats.getPlayTime();
            long hours = playTime / 3600;
            long minutes = (playTime % 3600) / 60;
            long seconds = playTime % 60;
            sender.sendMessage("§7  游戏时长: §f" + hours + "小时 " + minutes + "分 " + seconds + "秒");
            sender.sendMessage("§7  击杀数: §f" + stats.getKills());
            sender.sendMessage("§7  死亡数: §f" + stats.getDeaths());
            sender.sendMessage("§7  K/D: §f" + String.format("%.2f", stats.getDeaths() > 0 ? (double) stats.getKills() / stats.getDeaths() : stats.getKills()));
            sender.sendMessage("§7  名字颜色: §f" + stats.getNameColor());
            sender.sendMessage("§7  消息颜色: §f" + stats.getMessageColor());
            sender.sendMessage("§7  禁言状态: §f" + (stats.isMuted() ? "§c已禁言" : "§a正常"));
        } else {
            sender.sendMessage("§7[游戏统计] §c无记录");
        }
        sender.sendMessage("§6================================");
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
