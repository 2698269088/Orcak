package top.mcocet.orcak.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import top.mcocet.orcak.Orcak;
import top.mcocet.orcak.util.ScoreboardManager;

/**
 * 计分板玩家加入监听器
 * 在玩家加入服务器时自动显示计分板
 */
public class ScoreboardJoinListener implements Listener {

    private final Orcak plugin;

    public ScoreboardJoinListener(Orcak plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        ScoreboardManager manager = plugin.getScoreboardManager();
        if (manager == null) return;

        // 如果默认显示且功能启用
        if (manager.isEnabled() && plugin.getConfigManager().getConfig().getBoolean("scoreboard.default-show", true)) {
            // 延迟一点再显示，确保玩家完全加入
            if (plugin.isFolia()) {
                event.getPlayer().getScheduler().runDelayed(plugin, task -> {
                    if (event.getPlayer().isOnline()) {
                        manager.enableForPlayer(event.getPlayer());
                    }
                }, null, 5L);
            } else {
                org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (event.getPlayer().isOnline()) {
                        manager.enableForPlayer(event.getPlayer());
                    }
                }, 5L);
            }
        }
    }

    @EventHandler
    public void onPlayerQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        ScoreboardManager manager = plugin.getScoreboardManager();
        if (manager != null) {
            manager.disableForPlayer(event.getPlayer());
        }
    }
}
