package top.mcocet.orcak.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import top.mcocet.orcak.command.OrcakCommand.OrcakCommand;

/**
 * 跟随功能清理监听器
 * 当玩家退出游戏时自动清理跟随任务
 */
public class FollowCleanupListener implements Listener {
    
    private final OrcakCommand orcakCommand;
    
    public FollowCleanupListener(OrcakCommand orcakCommand) {
        this.orcakCommand = orcakCommand;
    }
    
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        
        // 停止跟随，并清理该玩家的 Ground 任务和临时位置锁
        orcakCommand.cleanupPlayerState(player);
    }
}
