package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * /orcak title [玩家] - 打开称号设置界面
 */
public class TitleSubCommand implements SubCommand {

    @Override
    public String name() {
        return "title";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.title")) {
            context.sendNoPermission(sender);
            return true;
        }
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return true;
        }

        Player admin = (Player) sender;
        if (args.length < 2) {
            context.getPlugin().getGuiManager().openTitleSelector(admin, admin, true);
            return true;
        }

        String targetName = args[1];
        Player target = Bukkit.getPlayer(targetName);
        if (target == null || !target.isOnline()) {
            sender.sendMessage("§c玩家 " + targetName + " 不在线。");
            return true;
        }

        context.getPlugin().getGuiManager().openTitleSelector(admin, target, true);
        sender.sendMessage("§a已打开玩家 " + target.getName() + " 的称号设置界面。");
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
