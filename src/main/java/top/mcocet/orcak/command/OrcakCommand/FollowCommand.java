package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * /orcak follow <玩家> - 管理员跟随玩家（位于目标头顶3格）
 */
public class FollowCommand implements SubCommand {

    private final CommandContext context;
    private final Map<UUID, Object> followTasks = new ConcurrentHashMap<>();

    public FollowCommand(CommandContext context) {
        this.context = context;
    }

    @Override
    public String name() {
        return "follow";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return true;
        }
        if (!sender.hasPermission("orcak.admin.follow")) {
            context.sendNoPermission(sender);
            return true;
        }

        Player admin = (Player) sender;
        if (followTasks.containsKey(admin.getUniqueId())) {
            stopFollowing(admin);
            sender.sendMessage("§a已停止跟随。");
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak follow <玩家>");
            sender.sendMessage("§7再次执行该命令可停止跟随");
            return true;
        }

        String playerName = args[1];
        Player targetPlayer = Bukkit.getPlayer(playerName);
        if (targetPlayer == null || !targetPlayer.isOnline()) {
            sender.sendMessage("§c玩家 " + playerName + " 不在线。");
            return true;
        }

        startFollowing(admin, targetPlayer);
        sender.sendMessage("§a开始跟随玩家: " + targetPlayer.getName());
        sender.sendMessage("§7再次执行 /orcak follow 可停止跟随");
        return true;
    }

    private void startFollowing(Player admin, Player target) {
        if (followTasks.containsKey(admin.getUniqueId())) {
            stopFollowing(admin);
        }

        Object task;
        if (context.getPlugin().isFolia()) {
            final Location initialAdminLocation = admin.getLocation().clone();
            task = target.getScheduler().runAtFixedRate(
                context.getPlugin(),
                (t) -> {
                    if (!admin.isOnline() || !target.isOnline()) {
                        stopFollowingIfActive(admin);
                        return;
                    }
                    Location targetLocation = target.getLocation().clone();
                    targetLocation.add(0, 3, 0);
                    targetLocation.setYaw(initialAdminLocation.getYaw());
                    targetLocation.setPitch(initialAdminLocation.getPitch());
                    admin.teleportAsync(targetLocation);
                },
                () -> stopFollowingIfActive(admin),
                2L,
                2L
            );
        } else {
            task = Bukkit.getScheduler().runTaskTimer(
                context.getPlugin(),
                () -> teleportAbovePlayer(admin, target),
                2L,
                2L
            );
        }

        followTasks.put(admin.getUniqueId(), task);
        context.getPlugin().getLogger().info("[Follow] " + admin.getName() + " 开始跟随 " + target.getName());
    }

    private void stopFollowing(Player admin) {
        Object task = followTasks.remove(admin.getUniqueId());
        if (task != null) {
            context.cancelTask(task);
            context.getPlugin().getLogger().info("[Follow] " + admin.getName() + " 已停止跟随");
        }
    }

    private void stopFollowingIfActive(Player player) {
        if (followTasks.containsKey(player.getUniqueId())) {
            stopFollowing(player);
        }
    }

    private void teleportAbovePlayer(Player admin, Player target) {
        if (!admin.isOnline() || !target.isOnline()) {
            stopFollowingIfActive(admin);
            return;
        }

        Location targetLocation = target.getLocation().clone();
        targetLocation.add(0, 3, 0);
        targetLocation.setYaw(admin.getLocation().getYaw());
        targetLocation.setPitch(admin.getLocation().getPitch());

        if (context.getPlugin().isFolia()) {
            admin.teleportAsync(targetLocation);
        } else {
            admin.teleport(targetLocation);
        }
    }

    @Override
    public void onPlayerQuit(UUID playerId) {
        Object task = followTasks.remove(playerId);
        context.cancelTask(task);
    }

    @Override
    public void cleanup() {
        for (UUID adminId : List.copyOf(followTasks.keySet())) {
            Object task = followTasks.remove(adminId);
            context.cancelTask(task);
        }
    }

    @Override
    public List<String> tabComplete(CommandContext context, CommandSender sender, String[] args) {
        if (args.length == 2) {
            return context.onlinePlayerNames(args[1]);
        }
        return List.of();
    }
}
