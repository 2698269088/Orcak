package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.command.CommandSender;

/**
 * /orcak reload - 重载配置文件
 */
public class ReloadCommand implements SubCommand {

    @Override
    public String name() {
        return "reload";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.reload")) {
            context.sendNoPermission(sender);
            return true;
        }

        sender.sendMessage("§e正在重载配置文件...");
        try {
            context.getPlugin().reloadPluginConfiguration();
            sender.sendMessage("§a配置文件重载成功！");
            sender.sendMessage("§7- 所有限制、消息、命令缓存和计分板配置已更新");
            sender.sendMessage("§7- 数据库类型等启动结构配置仍需重启服务器后生效");
            context.getPlugin().getLogger().info("配置文件已由 " + sender.getName() + " 重载");
        } catch (Exception e) {
            sender.sendMessage("§c配置文件重载失败: " + e.getMessage());
            context.getPlugin().getLogger().severe("配置文件重载失败: " + e.getMessage());
        }
        return true;
    }
}
