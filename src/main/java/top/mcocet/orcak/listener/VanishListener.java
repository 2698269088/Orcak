package top.mcocet.orcak.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import top.mcocet.orcak.Orcak;

/**
 * 隐身状态相关事件监听
 */
public class VanishListener implements Listener {

    private final Orcak plugin;

    public VanishListener(Orcak plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        plugin.getVanishManager().onPlayerJoin(event.getPlayer());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        plugin.getVanishManager().onPlayerQuit(event.getPlayer());
    }
}
