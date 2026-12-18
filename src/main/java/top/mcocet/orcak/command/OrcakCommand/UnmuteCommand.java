package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import top.mcocet.orcak.util.CMIHook;

import java.util.List;

/**
 * /orcak unmute <玩家> - 取消禁言玩家
 */
public class UnmuteCommand implements SubCommand {

    @Override
    public String name() {
        return "unmute";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.mute")) {
            context.sendNoPermission(sender);
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak unmute <玩家>");
            return true;
        }

        String playerName = args[1];
        OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerName);
        if (!offlinePlayer.hasPlayedBefore()) {
            sender.sendMessage("§c未找到玩家：" + playerName);
            return true;
        }

        boolean success = context.getDatabaseManager().unmutePlayer(offlinePlayer.getUniqueId(), playerName);
        if (success) {
            CMIHook.setMuted(offlinePlayer.getUniqueId(), false);
            sender.sendMessage("§a已成功取消禁言玩家: " + playerName);
            Player onlinePlayer = offlinePlayer.getPlayer();
            if (onlinePlayer != null && onlinePlayer.isOnline()) {
                onlinePlayer.sendMessage("§a你已被管理员解除禁言，现在可以发送聊天消息了！");
            }
        } else {
            sender.sendMessage("§c取消禁言失败，请重试。");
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
