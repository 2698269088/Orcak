package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.command.CommandSender;

/**
 * /orcak list - 列出有IP记录的玩家
 */
public class ListCommand implements SubCommand {

    @Override
    public String name() {
        return "list";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin")) {
            context.sendNoPermission(sender);
            return true;
        }

        java.util.List<java.util.Map<String, Object>> players = context.getDatabaseManager().getAllPlayers();
        if (players.isEmpty()) {
            sender.sendMessage("§e数据库中暂无玩家记录。");
            return true;
        }

        sender.sendMessage("§6========== §e数据库玩家列表 §6==========");
        sender.sendMessage("§7共 " + players.size() + " 名玩家");
        sender.sendMessage("");

        for (java.util.Map<String, Object> player : players) {
            String name = (String) player.get("name");
            String firstIp = (String) player.get("first_ip");
            String ip = (String) player.get("ip");
            int loginCount = (Integer) player.get("login_count");

            sender.sendMessage("§f" + name + " §7| 注册IP: §f" + (firstIp != null ? firstIp : "未知")
                + " §7| 当前IP: §f" + ip + " §7| 登录次数: §f" + loginCount);
        }
        sender.sendMessage("§6================================");
        return true;
    }
}
