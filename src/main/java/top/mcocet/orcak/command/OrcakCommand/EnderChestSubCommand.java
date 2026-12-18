package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import top.mcocet.orcak.util.CMIHook;
import top.mcocet.orcak.util.ContainerViewUtil;

import java.util.Collections;
import java.util.List;

/**
 * /orcak ec [玩家] - 打开自己的末影箱，或查看指定玩家的末影箱
 */
public class EnderChestSubCommand implements SubCommand {

    @Override
    public String name() {
        return "ec";
    }

    @Override
    public String permission() {
        return "orcak.command.ec";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return true;
        }
        Player viewer = (Player) sender;
        if (args.length < 2) {
            ContainerViewUtil.openOwnEnderChest(context.getPlugin(), viewer);
            return true;
        }

        if (!sender.hasPermission("orcak.admin.enderchest")) {
            sender.sendMessage("§c你没有权限查看其他玩家的末影箱。");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage("§c玩家 " + args[1] + " 不在线。");
            return true;
        }
        if (target.getUniqueId().equals(viewer.getUniqueId())) {
            ContainerViewUtil.openOwnEnderChest(context.getPlugin(), viewer);
            return true;
        }
        if (!CMIHook.openEnderChest(viewer, target)) {
            ContainerViewUtil.openEnderChestSnapshot(context.getPlugin(), viewer, target);
        }
        return true;
    }

    @Override
    public List<String> tabComplete(CommandContext context, CommandSender sender, String[] args) {
        if (args.length == 2 && sender.hasPermission("orcak.admin.enderchest")) {
            return context.onlinePlayerNames(args[1]);
        }
        return Collections.emptyList();
    }
}
