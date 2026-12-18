package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * /orcak unlockpos <玩家> - 解除玩家坐标锁定
 */
public class UnlockPosCommand implements SubCommand {

    @Override
    public String name() {
        return "unlockpos";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.lockpos")) {
            context.sendNoPermission(sender);
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak unlockpos <玩家>");
            sender.sendMessage("§7解除对指定玩家的位置锁定");
            return true;
        }

        String playerName = args[1];
        Player targetPlayer = Bukkit.getPlayer(playerName);
        if (targetPlayer == null || !targetPlayer.isOnline()) {
            sender.sendMessage("§c玩家 " + playerName + " 不在线。");
            return true;
        }

        if (!context.getPlugin().isPlayerPositionLocked(targetPlayer)) {
            sender.sendMessage("§c玩家 " + playerName + " 的位置未被锁定。");
            return true;
        }

        context.getPlugin().unlockPlayerPosition(targetPlayer);
        sender.sendMessage("§a已解锁玩家 " + targetPlayer.getName() + " 的位置锁定。");
        targetPlayer.sendMessage("§a管理员已解锁你的位置锁定，你现在可以自由移动了。");
        context.getPlugin().getLogger().info("[UnlockPos] " + sender.getName() + " 解锁了 " + targetPlayer.getName() + " 的位置锁定");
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
