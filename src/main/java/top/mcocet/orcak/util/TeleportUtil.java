package top.mcocet.orcak.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import top.mcocet.orcak.Orcak;

/**
 * 传送与线程调度工具，兼容 Folia 区域线程模型
 */
public final class TeleportUtil {

    private TeleportUtil() {
    }

    public static void teleport(Orcak plugin, Player player, Location destination) {
        if (destination == null || destination.getWorld() == null) {
            return;
        }
        if (plugin.isFolia()) {
            player.teleportAsync(destination);
        } else {
            player.teleport(destination);
        }
    }

    /**
     * 在目标玩家所属线程执行操作
     */
    public static void runForPlayer(Orcak plugin, Player player, Runnable action) {
        if (plugin.isFolia()) {
            player.getScheduler().run(plugin, task -> action.run(), null);
        } else if (Bukkit.isPrimaryThread()) {
            action.run();
        } else {
            Bukkit.getScheduler().runTask(plugin, action);
        }
    }

    /**
     * 延迟在目标玩家所属线程执行操作
     */
    public static void runForPlayerDelayed(Orcak plugin, Player player, Runnable action, long delayTicks) {
        long delay = Math.max(1L, delayTicks);
        if (plugin.isFolia()) {
            player.getScheduler().runDelayed(plugin, task -> action.run(), null, delay);
        } else {
            Bukkit.getScheduler().runTaskLater(plugin, action, delay);
        }
    }
}
