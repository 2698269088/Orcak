package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;

/**
 * /orcak muteall - 切换全局禁言
 */
public class MuteAllCommand implements SubCommand {

    @Override
    public String name() {
        return "muteall";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.mute")) {
            context.sendNoPermission(sender);
            return true;
        }

        boolean newState = !context.getPlugin().isGlobalMuted();
        context.getPlugin().setGlobalMuted(newState);

        if (newState) {
            sender.sendMessage("§a已开启全员禁言。所有非管理员玩家将无法发送聊天消息。");
            Bukkit.broadcastMessage("§c服务器已开启全员禁言！");
        } else {
            sender.sendMessage("§a已关闭全员禁言。玩家可以正常发送聊天消息。");
            Bukkit.broadcastMessage("§a服务器已关闭全员禁言。");
        }

        context.getPlugin().getLogger().info("[MuteAll] " + sender.getName() + (newState ? " 开启了全员禁言" : " 关闭了全员禁言"));
        return true;
    }
}
