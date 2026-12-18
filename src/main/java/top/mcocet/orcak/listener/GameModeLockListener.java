package top.mcocet.orcak.listener;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import top.mcocet.orcak.Orcak;

/**
 * 游戏模式锁定监听器
 * 防止被锁定的玩家游戏模式被修改，锁定状态持久化在数据库中
 */
public class GameModeLockListener implements Listener {

    private final Orcak plugin;

    public GameModeLockListener(Orcak plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        Player player = event.getPlayer();
        if (!plugin.isPlayerGameModeLocked(player)) {
            return;
        }

        GameMode lockedMode = plugin.getLockedGameMode(player);
        if (lockedMode != null && event.getNewGameMode() != lockedMode) {
            event.setCancelled(true);
            player.sendMessage("§c你的游戏模式已被管理员锁定，无法修改！");
            player.sendMessage("§7当前锁定模式: " + getGameModeName(lockedMode));
            plugin.getLogger().info("[GameModeLock] " + player.getName()
                + " 尝试修改游戏模式但被阻止（锁定为: " + getGameModeName(lockedMode) + "）");
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!plugin.isPlayerGameModeLocked(player)) {
            return;
        }
        GameMode lockedMode = plugin.getLockedGameMode(player);
        if (lockedMode == null || player.getGameMode() == lockedMode) {
            return;
        }
        // 玩家离线期间模式发生变化时，登录后强制恢复为锁定模式
        if (plugin.isFolia()) {
            player.getScheduler().runDelayed(plugin, task -> {
                if (player.isOnline()) {
                    player.setGameMode(lockedMode);
                }
            }, null, 1L);
        } else {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    player.setGameMode(lockedMode);
                }
            }, 1L);
        }
    }

    /**
     * 获取游戏模式的中文名称
     */
    public static String getGameModeName(GameMode mode) {
        if (mode == null) {
            return "未知";
        }
        switch (mode) {
            case SURVIVAL:
                return "生存模式";
            case CREATIVE:
                return "创造模式";
            case ADVENTURE:
                return "冒险模式";
            case SPECTATOR:
                return "旁观模式";
            default:
                return mode.toString();
        }
    }
}
