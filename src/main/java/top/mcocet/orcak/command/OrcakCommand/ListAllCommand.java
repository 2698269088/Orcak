package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.command.CommandSender;

/**
 * /orcak listall - 列出 player_stats 中所有玩家（包含没有 IP 记录的玩家）
 */
public class ListAllCommand implements SubCommand {

    @Override
    public String name() {
        return "listall";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin")) {
            context.sendNoPermission(sender);
            return true;
        }

        java.util.List<java.util.Map<String, Object>> players = context.getDatabaseManager().getAllStatsPlayers();
        if (players.isEmpty()) {
            sender.sendMessage("§e数据库中暂无玩家记录。");
            return true;
        }

        sender.sendMessage("§6========== §e所有玩家列表 §6==========");
        sender.sendMessage("§7共 " + players.size() + " 名玩家（包含统计记录）");
        sender.sendMessage("");

        for (java.util.Map<String, Object> player : players) {
            String name = (String) player.get("name");
            String firstIp = (String) player.get("first_ip");
            String ip = (String) player.get("ip");
            int loginCount = (Integer) player.get("login_count");
            long playTime = (Long) player.get("play_time");
            int kills = (Integer) player.get("kills");
            int deaths = (Integer) player.get("deaths");
            boolean isMuted = (Boolean) player.get("is_muted");

            long hours = playTime / 3600;
            long minutes = (playTime % 3600) / 60;

            StringBuilder line = new StringBuilder();
            line.append("§f").append(name);
            line.append(" §7| 注册IP: §f").append(firstIp != null ? firstIp : "无");
            line.append(" §7| 当前IP: §f").append(ip != null ? ip : "无");
            line.append(" §7| 登录: §f").append(loginCount);
            line.append(" §7| 时长: §f").append(hours).append("h").append(minutes).append("m");
            line.append(" §7| K/D: §f").append(kills).append("/").append(deaths);
            if (isMuted) {
                line.append(" §c[禁言]");
            }
            sender.sendMessage(line.toString());
        }
        sender.sendMessage("§6================================");
        return true;
    }
}
