package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * /orcak lockpos <玩家> [x] [y] [z] [世界] - 锁定玩家坐标
 */
public class LockPosCommand implements SubCommand {

    @Override
    public String name() {
        return "lockpos";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.lockpos")) {
            context.sendNoPermission(sender);
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak lockpos <玩家> [x] [y] [z] [世界]");
            sender.sendMessage("§7不指定坐标时锁定玩家当前坐标，指定坐标时锁定到指定坐标");
            sender.sendMessage("§7示例: /orcak lockpos Steve (锁定到当前坐标)");
            sender.sendMessage("§7示例: /orcak lockpos Steve 100 64 200 world (锁定到指定坐标)");
            return true;
        }

        String playerName = args[1];
        Player targetPlayer = Bukkit.getPlayer(playerName);
        if (targetPlayer == null || !targetPlayer.isOnline()) {
            sender.sendMessage("§c玩家 " + playerName + " 不在线。");
            return true;
        }

        if (args.length == 2) {
            Location currentLocation = targetPlayer.getLocation();
            context.getPlugin().lockPlayerPosition(targetPlayer, currentLocation);

            sender.sendMessage("§a已锁定玩家 " + targetPlayer.getName() + " 的坐标到当前位置: " +
                "X:" + String.format("%.2f", currentLocation.getX()) +
                ", Y:" + String.format("%.2f", currentLocation.getY()) +
                ", Z:" + String.format("%.2f", currentLocation.getZ()) +
                ", 世界:" + currentLocation.getWorld().getName());
            targetPlayer.sendMessage("§c你的坐标已被管理员锁定，无法移动！");
        } else if (args.length >= 5) {
            double x, y, z;
            String worldName;
            try {
                x = Double.parseDouble(args[2]);
                y = Double.parseDouble(args[3]);
                z = Double.parseDouble(args[4]);
                worldName = args.length >= 6 ? args[5] : targetPlayer.getWorld().getName();
            } catch (NumberFormatException e) {
                sender.sendMessage("§c坐标必须为数字。");
                return true;
            }

            World world = Bukkit.getWorld(worldName);
            if (world == null) {
                sender.sendMessage("§c世界 " + worldName + " 不存在。");
                return true;
            }

            Location targetLocation = new Location(world, x, y, z,
                targetPlayer.getLocation().getYaw(), targetPlayer.getLocation().getPitch());
            context.getPlugin().lockPlayerPosition(targetPlayer, targetLocation);

            sender.sendMessage("§a已锁定玩家 " + targetPlayer.getName() + " 的坐标到: " +
                "X:" + String.format("%.2f", x) +
                ", Y:" + String.format("%.2f", y) +
                ", Z:" + String.format("%.2f", z) +
                ", 世界:" + worldName);
            targetPlayer.sendMessage("§c你的坐标已被管理员锁定到指定位置，无法移动！");

            if (context.getPlugin().isFolia()) {
                targetPlayer.teleportAsync(targetLocation);
            } else {
                targetPlayer.teleport(targetLocation);
            }
        } else {
            sender.sendMessage("§c参数数量错误。");
            sender.sendMessage("§7用法: /orcak lockpos <玩家> [x] [y] [z] [世界]");
            return true;
        }

        context.getPlugin().getLogger().info("[LockPos] " + sender.getName() + " 锁定了 " + targetPlayer.getName() + " 的坐标");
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
