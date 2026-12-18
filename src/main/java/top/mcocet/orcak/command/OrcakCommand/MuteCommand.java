package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import top.mcocet.orcak.util.CMIHook;

import java.util.List;

/**
 * /orcak mute <玩家> - 禁言玩家
 */
public class MuteCommand implements SubCommand {

    @Override
    public String name() {
        return "mute";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.mute")) {
            context.sendNoPermission(sender);
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak mute <玩家>");
            return true;
        }

        String playerName = args[1];
        OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerName);
        if (!offlinePlayer.hasPlayedBefore()) {
            sender.sendMessage("§c未找到玩家：" + playerName);
            return true;
        }

        boolean success = context.getDatabaseManager().mutePlayer(offlinePlayer.getUniqueId(), playerName);
        if (success) {
            CMIHook.setMuted(offlinePlayer.getUniqueId(), true);
            sender.sendMessage("§a已成功禁言玩家: " + playerName);
            Player onlinePlayer = offlinePlayer.getPlayer();
            if (onlinePlayer != null && onlinePlayer.isOnline()) {
                onlinePlayer.sendMessage("§c你已被管理员禁言，无法发送聊天消息！");
            }
        } else {
            sender.sendMessage("§c禁言失败，请重试。");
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
