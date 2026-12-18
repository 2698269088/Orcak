package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.command.CommandSender;

/**
 * /orcak adjustban <玩家> <分钟> - 调整投票封禁时间（0=解封）
 */
public class AdjustBanCommand implements SubCommand {

    @Override
    public String name() {
        return "adjustban";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.adjustban")) {
            context.sendNoPermission(sender);
            return true;
        }

        if (args.length < 3) {
            sender.sendMessage("§c用法: /orcak adjustban <玩家> <分钟>");
            sender.sendMessage("§7将封禁时间调整为指定分钟数，0表示解封");
            return true;
        }

        String playerName = args[1];
        int minutes;
        try {
            minutes = Integer.parseInt(args[2]);
        } catch (NumberFormatException e) {
            sender.sendMessage("§c分钟数必须为整数。");
            return true;
        }

        boolean success = context.getTempBanManager().adjustBanTime(playerName, minutes);
        if (success) {
            if (minutes <= 0) {
                sender.sendMessage("§a已解封玩家: " + playerName);
            } else {
                sender.sendMessage("§a已将玩家 " + playerName + " 的封禁时间调整为 " + minutes + " 分钟");
            }
            context.getPlugin().getLogger().info("[AdjustBan] " + sender.getName() + " 调整 " + playerName + " 封禁时间为 " + minutes + " 分钟");
        } else {
            sender.sendMessage("§c操作失败，玩家 " + playerName + " 可能未被本插件封禁。");
        }
        return true;
    }
}
