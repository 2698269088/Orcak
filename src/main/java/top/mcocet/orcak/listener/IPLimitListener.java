package top.mcocet.orcak.listener;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import top.mcocet.orcak.Orcak;
import top.mcocet.orcak.util.ConfigManager;
import top.mcocet.orcak.util.DatabaseManager;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * IP限制监听器
 * 限制单个IP的最大注册玩家数和同时在线登录数
 */
public class IPLimitListener implements Listener {

    private final JavaPlugin plugin;
    private final ConfigManager configManager;
    private final DatabaseManager databaseManager;

    // 记录当前在线玩家的IP地址
    private final Map<String, String> playerIpMap = new ConcurrentHashMap<>();

    public IPLimitListener(JavaPlugin plugin, ConfigManager configManager, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.databaseManager = databaseManager;
    }

    /**
     * 检查IP是否在排除列表中
     */
    private boolean isExcludedIp(String ip) {
        List<String> excludedIps = configManager.getConfig().getStringList("ip-limits.excluded-ips");
        return excludedIps != null && excludedIps.contains(ip);
    }

    /**
     * 监听玩家加入事件
     * 检查注册限制和登录限制，并记录玩家IP地址
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!configManager.getConfig().getBoolean("ip-limits.enabled", true)) {
            return;
        }

        Player player = event.getPlayer();
        String ip = player.getAddress().getAddress().getHostAddress();

        // 检查IP是否在排除列表中
        if (isExcludedIp(ip)) {
            playerIpMap.put(player.getName(), ip);
            databaseManager.updatePlayerIpRecord(player.getUniqueId().toString(), player.getName(), ip);
            return;
        }

        // 先查询该玩家是否已有注册记录
        boolean isRegistered = databaseManager.isPlayerRegistered(player.getUniqueId().toString());

        if (!isRegistered) {
            // 新玩家：检查该IP的注册数量是否已达上限
            int maxRegistrations = configManager.getConfig().getInt("ip-limits.max-registrations", 5);
            int currentRegistrations = databaseManager.getRegistrationCountByIp(ip);

            if (currentRegistrations >= maxRegistrations) {
                String message = configManager.getConfig().getString("ip-limits.register-limit-message",
                        "&c该IP已达到最大注册数量限制！");
                String finalMessage = ChatColor.translateAlternateColorCodes('&', message);
                plugin.getLogger().info("玩家 " + player.getName() + " (IP: " + ip + ") 被踢出：已达到最大注册数量限制 "
                        + currentRegistrations + "/" + maxRegistrations);
                // 延迟踢出，避免Folia/Luminol中PlayerJoinEvent内直接kick导致崩溃
                scheduleKick(player, finalMessage);
                return;
            }
        }

        // 检查该IP的当前在线登录数量是否已达上限
        int maxLogins = configManager.getConfig().getInt("ip-limits.max-logins", 3);
        int currentLogins = getOnlineLoginCountByIp(ip, player.getName());

        if (currentLogins >= maxLogins) {
            String message = configManager.getConfig().getString("ip-limits.login-limit-message",
                    "&c该IP已达到最大同时在线登录数量限制！");
            String finalMessage = ChatColor.translateAlternateColorCodes('&', message);
            plugin.getLogger().info("玩家 " + player.getName() + " (IP: " + ip + ") 被踢出：已达到最大同时在线登录数量限制 "
                    + currentLogins + "/" + maxLogins);
            // 延迟踢出，避免Folia/Luminol中PlayerJoinEvent内直接kick导致崩溃
            scheduleKick(player, finalMessage);
            return;
        }

        // 记录玩家IP
        playerIpMap.put(player.getName(), ip);

        // 更新数据库中的IP记录
        databaseManager.updatePlayerIpRecord(player.getUniqueId().toString(), player.getName(), ip);
    }

    /**
     * 延迟踢出玩家
     * 在Folia/Luminol环境中，PlayerJoinEvent内直接调用kickPlayer会导致内部状态不一致而崩溃
     */
    private void scheduleKick(Player player, String reason) {
        if (plugin instanceof Orcak && ((Orcak) plugin).isFolia()) {
            player.getScheduler().runDelayed(plugin, (task) -> {
                if (player.isOnline()) {
                    player.kickPlayer(reason);
                }
            }, null, 1L);
        } else {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) {
                    player.kickPlayer(reason);
                }
            });
        }
    }

    /**
     * 监听玩家退出事件
     * 移除玩家IP记录
     */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        playerIpMap.remove(event.getPlayer().getName());
    }

    /**
     * 获取指定IP的当前在线登录数量（排除指定玩家）
     */
    private int getOnlineLoginCountByIp(String ip, String excludePlayerName) {
        int count = 0;
        for (Map.Entry<String, String> entry : playerIpMap.entrySet()) {
            if (entry.getValue().equals(ip) && !entry.getKey().equals(excludePlayerName)) {
                count++;
            }
        }
        return count;
    }

}
