package top.mcocet.orcak.listener;

import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import top.mcocet.orcak.util.ConfigManager;
import top.mcocet.orcak.Orcak;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 攻击频率限制监听器
 * 限制特定武器的攻击频率，防止高频连击
 * 默认限制重锤(MACE)，每次攻击间隔不超过200ms
 */
public class AttackRateLimitListener implements Listener {

    private final Orcak plugin;
    private final ConfigManager configManager;
    // 存储玩家上次攻击时间（毫秒）
    private final Map<UUID, Long> lastAttackTime = new ConcurrentHashMap<>();

    public AttackRateLimitListener(Orcak plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
    }

    /**
     * 监听实体被实体伤害事件
     * 使用HIGHEST优先级，确保在其他插件之后处理
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        if (!isEnabled()) {
            return;
        }

        Entity damager = event.getDamager();

        // 只处理玩家造成的伤害
        if (!(damager instanceof Player)) {
            return;
        }

        Player player = (Player) damager;

        // 检查是否为管理员，如果是则跳过限制
        if (shouldBypassForAdmins() && isAdmin(player)) {
            return;
        }

        // 获取玩家手持物品
        ItemStack itemInHand = player.getInventory().getItemInMainHand();
        Material itemType = itemInHand.getType();

        // 检查手持物品是否在限制列表中
        if (!isRestrictedWeapon(itemType)) {
            return;
        }

        UUID playerId = player.getUniqueId();
        long currentTime = System.currentTimeMillis();
        long minInterval = getMinInterval();

        Long lastTime = lastAttackTime.get(playerId);

        if (lastTime != null) {
            long elapsed = currentTime - lastTime;

            // 如果攻击间隔小于最小间隔，取消攻击
            if (elapsed < minInterval) {
                event.setCancelled(true);

                // 发送提示消息
                if (shouldSendWarning()) {
                    sendWarning(player, elapsed, minInterval);
                }
                return;
            }
        }

        // 更新上次攻击时间
        lastAttackTime.put(playerId, currentTime);
    }

    /**
     * 检查玩家是否为管理员
     */
    private boolean isAdmin(Player player) {
        return player.isOp() || player.hasPermission("orcak.attackrate.bypass");
    }

    /**
     * 检查物品是否在限制武器列表中
     */
    private boolean isRestrictedWeapon(Material material) {
        List<String> weapons = getRestrictedWeapons();
        if (weapons == null || weapons.isEmpty()) {
            return false;
        }

        String itemName = material.name();
        for (String weapon : weapons) {
            if (weapon != null && weapon.equalsIgnoreCase(itemName)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 发送警告消息给玩家
     */
    private void sendWarning(Player player, long elapsed, long minInterval) {
        String messageTemplate = getWarningMessage();

        // 替换占位符
        final String message = messageTemplate
            .replace("{elapsed}", String.valueOf(elapsed))
            .replace("{interval}", String.valueOf(minInterval));

        // 异步事件中需要使用同步任务发送消息
        if (plugin.isFolia()) {
            player.getScheduler().run(plugin, (task) -> {
                player.sendMessage(colorize(message));
            }, null);
        } else {
            org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
                player.sendMessage(colorize(message));
            });
        }
    }

    /**
     * 将颜色代码转换为实际颜色
     */
    private String colorize(String message) {
        return message.replace('&', '§');
    }

    /**
     * 是否启用攻击频率限制
     */
    private boolean isEnabled() {
        return configManager.getConfig().getBoolean("attack-rate-limit.enabled", true);
    }

    /**
     * 管理员是否不受限制
     */
    private boolean shouldBypassForAdmins() {
        return configManager.getConfig().getBoolean("attack-rate-limit.bypass-for-admins", true);
    }

    /**
     * 是否发送警告消息
     */
    private boolean shouldSendWarning() {
        return configManager.getConfig().getBoolean("attack-rate-limit.send-warning", true);
    }

    /**
     * 获取最小攻击间隔（毫秒）
     */
    private long getMinInterval() {
        return configManager.getConfig().getLong("attack-rate-limit.min-interval-ms", 200);
    }

    /**
     * 获取限制武器列表
     */
    private List<String> getRestrictedWeapons() {
        return configManager.getConfig().getStringList("attack-rate-limit.restricted-weapons");
    }

    /**
     * 获取警告消息模板
     */
    private String getWarningMessage() {
        return configManager.getConfig().getString("attack-rate-limit.warning-message",
            "&c你的攻击速度过快！请等待 {interval}ms 后再攻击");
    }
}
