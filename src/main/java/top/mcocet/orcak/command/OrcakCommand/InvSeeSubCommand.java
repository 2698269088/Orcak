package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import top.mcocet.orcak.util.CMIHook;
import top.mcocet.orcak.util.ContainerViewUtil;

import java.util.Collections;
import java.util.List;

/**
 * /orcak invsee <玩家> - 查看并管理玩家背包
 */
public class InvSeeSubCommand implements SubCommand {

    @Override
    public String name() {
        return "invsee";
    }

    @Override
    public String permission() {
        return "orcak.admin.invsee";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak invsee <玩家>");
            return true;
        }
        Player viewer = (Player) sender;
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage("§c玩家 " + args[1] + " 不在线。");
            return true;
        }
        if (target.getUniqueId().equals(viewer.getUniqueId())) {
            sender.sendMessage("§e请直接打开自己的背包界面。");
            return true;
        }
        if (!CMIHook.openPlayerInventory(viewer, target)) {
            ContainerViewUtil.openPlayerInventory(context.getPlugin(), viewer, target);
        }
        return true;
    }

    @Override
    public List<String> tabComplete(CommandContext context, CommandSender sender, String[] args) {
        if (args.length == 2) {
            return context.onlinePlayerNames(args[1]);
        }
        return Collections.emptyList();
    }
}
