package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * /orcak gui - 打开 Orcak 管理界面
 */
public class GuiCommand implements SubCommand {

    @Override
    public String name() {
        return "gui";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return true;
        }
        if (!sender.hasPermission("orcak.admin")) {
            context.sendNoPermission(sender);
            return true;
        }

        context.getPlugin().getGuiManager().openMainPanel((Player) sender);
        return true;
    }
}
