package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.command.CommandSender;

/**
 * /orcak unban <玩家> - 解封被投票封禁的玩家
 */
public class UnbanCommand implements SubCommand {

    @Override
    public String name() {
        return "unban";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.unban")) {
            context.sendNoPermission(sender);
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak unban <玩家>");
            return true;
        }

        String playerName = args[1];
        boolean success = context.getTempBanManager().unbanPlayer(playerName);
        if (success) {
            sender.sendMessage("§a已成功解封玩家: " + playerName);
            context.getPlugin().getLogger().info("[Unban] " + sender.getName() + " 解封了 " + playerName);
        } else {
            sender.sendMessage("§c玩家 " + playerName + " 未被封禁或解封失败。");
        }
        return true;
    }
}
