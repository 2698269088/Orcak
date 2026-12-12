package top.mcocet.orcak.listener;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import top.mcocet.orcak.util.ConfigManager;
import top.mcocet.orcak.Orcak;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 物品数量限制监听器
 * 限制玩家背包中某些物品的最大数量
 */
public class ItemLimitListener implements Listener {

    private final Orcak plugin;
    private final ConfigManager configManager;

    // 缓存物品数量限制配置
    private final Map<Material, Integer> itemLimits = new ConcurrentHashMap<>();

    public ItemLimitListener(Orcak plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        reloadLimits();
    }

    /**
     * 重新加载物品数量限制配置
     */
    public void reloadLimits() {
        itemLimits.clear();
        List<String> limits = configManager.getConfig().getStringList("item-limits.items");
        for (String limit : limits) {
            if (limit == null || limit.isBlank()) {
                continue;
            }
            String[] parts = limit.split(":");
            if (parts.length == 2) {
                try {
                    Material material = Material.matchMaterial(parts[0].toUpperCase().trim());
                    int maxCount = Integer.parseInt(parts[1].trim());
                    if (material != null && maxCount > 0) {
                        itemLimits.put(material, maxCount);
                    }
                } catch (NumberFormatException e) {
                    plugin.getLogger().warning("无效的物品数量限制配置: " + limit);
                }
            }
        }
    }

    /**
     * 监听玩家加入事件
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!isEnabled()) {
            return;
        }
        checkAndRemoveExcessItems(event.getPlayer());
    }

    /**
     * 监听玩家打开背包事件
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!isEnabled()) {
            return;
        }
        if (event.getPlayer() instanceof Player) {
            checkAndRemoveExcessItems((Player) event.getPlayer());
        }
    }

    /**
     * 监听玩家拾取物品事件
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerPickupItem(PlayerPickupItemEvent event) {
        if (!isEnabled()) {
            return;
        }
        Player player = event.getPlayer();
        if (isAdmin(player)) {
            return;
        }
        ItemStack item = event.getItem().getItemStack();
        int limit = getLimit(item.getType());
        if (limit > 0) {
            int currentCount = getTotalItemCount(player, item.getType());
            int newCount = currentCount + item.getAmount();
            if (newCount > limit) {
                int excess = newCount - limit;
                if (excess >= item.getAmount()) {
                    // 全部超出限制，取消拾取
                    event.setCancelled(true);
                    event.getItem().remove();
                    notifyPlayer(player, item.getType(), limit);
                } else {
                    // 部分超出限制，减少拾取数量
                    item.setAmount(item.getAmount() - excess);
                    notifyPlayer(player, item.getType(), limit);
                }
                logRemoval(player, item.getType(), excess);
            }
        }
    }

    /**
     * 监听物品点击事件
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!isEnabled()) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (isAdmin(player)) {
            return;
        }
        // 延迟检查，确保物品已放入背包
        // 使用 Folia 兼容的调度方式
        if (plugin.isFolia()) {
            player.getScheduler().run(plugin, scheduledTask -> {
                checkAndRemoveExcessItems(player);
            }, null);
        } else {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                checkAndRemoveExcessItems(player);
            });
        }
    }

    /**
     * 检查并移除玩家背包中超出限制的物品
     */
    public void checkAndRemoveExcessItems(Player player) {
        if (isAdmin(player)) {
            return;
        }
        for (Map.Entry<Material, Integer> entry : itemLimits.entrySet()) {
            Material material = entry.getKey();
            int limit = entry.getValue();
            int currentCount = getTotalItemCount(player, material);
            if (currentCount > limit) {
                int excess = currentCount - limit;
                removeExcessItems(player, material, excess);
                notifyPlayer(player, material, limit);
                logRemoval(player, material, excess);
            }
        }
    }

    /**
     * 获取玩家背包中某种物品的总数量
     */
    private int getTotalItemCount(Player player, Material material) {
        int count = 0;
        // 检查主背包
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.getType() == material) {
                count += item.getAmount();
            }
        }
        // 检查副手
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (offhand != null && offhand.getType() == material) {
            count += offhand.getAmount();
        }
        // 检查装备栏
        for (ItemStack item : player.getInventory().getArmorContents()) {
            if (item != null && item.getType() == material) {
                count += item.getAmount();
            }
        }
        return count;
    }

    /**
     * 移除超出限制的物品
     */
    private void removeExcessItems(Player player, Material material, int excess) {
        // 从主背包开始移除
        for (int i = 0; i < player.getInventory().getSize() && excess > 0; i++) {
            ItemStack item = player.getInventory().getItem(i);
            if (item != null && item.getType() == material) {
                if (item.getAmount() <= excess) {
                    excess -= item.getAmount();
                    player.getInventory().setItem(i, null);
                } else {
                    item.setAmount(item.getAmount() - excess);
                    excess = 0;
                }
            }
        }
        // 如果还有剩余需要移除，检查副手
        if (excess > 0) {
            ItemStack offhand = player.getInventory().getItemInOffHand();
            if (offhand != null && offhand.getType() == material) {
                if (offhand.getAmount() <= excess) {
                    excess -= offhand.getAmount();
                    player.getInventory().setItemInOffHand(null);
                } else {
                    offhand.setAmount(offhand.getAmount() - excess);
                    excess = 0;
                }
            }
        }
    }

    /**
     * 获取物品的最大数量限制
     */
    private int getLimit(Material material) {
        return itemLimits.getOrDefault(material, 0);
    }

    /**
     * 检查玩家是否为管理员
     */
    private boolean isAdmin(Player player) {
        if (player == null) return false;
        return player.isOp() || player.hasPermission("orcak.itemlimit.bypass");
    }

    /**
     * 通知玩家物品超出限制
     */
    private void notifyPlayer(Player player, Material material, int limit) {
        if (!shouldNotifyPlayer() || player == null) {
            return;
        }
        String message = getNotifyMessage().replace("%item%", material.name()).replace("%limit%", String.valueOf(limit));
        message = message.replace('&', '§');
        player.sendMessage(message);
    }

    /**
     * 记录移除日志
     */
    private void logRemoval(Player player, Material material, int amount) {
        if (!shouldLogRemoval()) {
            return;
        }
        plugin.getLogger().warning(String.format(
                "[物品数量限制] 玩家 %s 的物品 %s 超出限制，已移除 %d 个",
                player.getName(), material.name(), amount));
    }

    /**
     * 是否启用物品数量限制
     */
    private boolean isEnabled() {
        return configManager.getConfig().getBoolean("item-limits.enabled", true);
    }

    /**
     * 是否通知玩家
     */
    private boolean shouldNotifyPlayer() {
        return configManager.getConfig().getBoolean("item-limits.notify-player", true);
    }

    /**
     * 获取通知消息
     */
    private String getNotifyMessage() {
        return configManager.getConfig().getString("item-limits.notify-message",
                "&c物品 %item% 数量超过限制（最大 %limit% 个），已移除超出部分");
    }

    /**
     * 是否记录日志
     */
    private boolean shouldLogRemoval() {
        return configManager.getConfig().getBoolean("item-limits.log-removal", true);
    }
}