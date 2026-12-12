package top.mcocet.orcak.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import top.mcocet.orcak.util.DatabaseManager;
import top.mcocet.orcak.Orcak;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 玩家数据监听器
 * 记录玩家的登录、登出、击杀和死亡事件
 */
public class PlayerDataListener implements Listener {
    
    private final Orcak plugin;
    private final DatabaseManager databaseManager;
    private final Map<UUID, Object> playTimeTasks = new ConcurrentHashMap<>();
    
    public PlayerDataListener(Orcak plugin, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
    }
    
    /**
     * 玩家加入服务器
     */
    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        try {
            databaseManager.onPlayerLogin(uuid, player.getName());
        } catch (RuntimeException e) {
            plugin.getLogger().severe("加载玩家数据失败，拒绝本次登录: " + player.getName() + " - " + e.getMessage());
            player.kickPlayer("§c服务器数据暂不可用，请稍后重试。");
            return;
        }

        // 同一玩家重复加入时，先取消旧任务，避免任务累积
        cancelPlayTimeTask(uuid);

        // 启动实时计时任务 (Folia 兼容)
        Object task;
        if (plugin.isFolia()) {
            task = player.getScheduler().runAtFixedRate(plugin, (scheduledTask) -> {
                if (player.isOnline()) {
                    databaseManager.updatePlayTime(uuid);
                }
            }, () -> playTimeTasks.remove(uuid), 1L, 20L);
        } else {
            task = org.bukkit.Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, () -> {
                if (player.isOnline()) {
                    databaseManager.updatePlayTime(uuid);
                }
            }, 0L, 20L);
        }
        playTimeTasks.put(uuid, task);
    }
    
    /**
     * 玩家离开服务器
     */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        cancelPlayTimeTask(player.getUniqueId());
        try {
            databaseManager.onPlayerLogout(player.getUniqueId(), player.getName());
        } catch (RuntimeException e) {
            plugin.getLogger().severe("保存玩家退出数据失败: " + player.getName() + " - " + e.getMessage());
        }
    }

    private void cancelPlayTimeTask(UUID uuid) {
        Object task = playTimeTasks.remove(uuid);
        if (task instanceof org.bukkit.scheduler.BukkitTask) {
            ((org.bukkit.scheduler.BukkitTask) task).cancel();
        } else if (task instanceof io.papermc.paper.threadedregions.scheduler.ScheduledTask) {
            ((io.papermc.paper.threadedregions.scheduler.ScheduledTask) task).cancel();
        }
    }
    
    /**
     * 实体受到伤害（用于统计击杀）
     */
    @EventHandler
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        // 检查是否是玩家击杀玩家
        if (event.getDamager() instanceof Player && event.getEntity() instanceof Player) {
            Player damager = (Player) event.getDamager();
            Player victim = (Player) event.getEntity();
            
            // 如果伤害足以致命，记录击杀（实际死亡在PlayerDeathEvent中处理更准确）
            // 这里先不处理，等待死亡事件
        }
    }
    
    /**
     * 玩家死亡事件
     */
    @EventHandler
    public void onPlayerDeath(org.bukkit.event.entity.PlayerDeathEvent event) {
        Player victim = event.getEntity();
        
        try {
            // 记录受害者死亡
            databaseManager.onPlayerDeath(victim.getUniqueId(), victim.getName());

            // 检查是否有击杀者
            if (victim.getKiller() != null) {
                Player killer = victim.getKiller();
                databaseManager.onPlayerKill(killer.getUniqueId(), killer.getName());
            }
        } catch (RuntimeException e) {
            plugin.getLogger().severe("记录玩家死亡数据失败: " + victim.getName() + " - " + e.getMessage());
        }
    }
}
