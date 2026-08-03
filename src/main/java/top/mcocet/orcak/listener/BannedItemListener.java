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

import top.mcocet.orcak.Orcak;
import top.mcocet.orcak.util.BannedItemsManager;
import top.mcocet.orcak.util.ConfigManager;

/**
 * 违禁物品监听器
 * 检测玩家背包中的违禁物品并自动移除
 */
public class BannedItemListener implements Listener {

    private final Orcak plugin;
    private final BannedItemsManager bannedItemsManager;
    private final ConfigManager configManager;

    public BannedItemListener(Orcak plugin, ConfigManager configManager, BannedItemsManager bannedItemsManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.bannedItemsManager = bannedItemsManager;
    }

    /**
     * 监听玩家加入事件
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!isEnabled()) {
            return;
        }
        checkAndRemoveBannedItems(event.getPlayer());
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
            checkAndRemoveBannedItems((Player) event.getPlayer());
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
        if (bannedItemsManager.isBannedItem(item)) {
            event.setCancelled(true);
            event.getItem().remove();
            notifyPlayer(player, item);
            logRemoval(player, item);
        }
    }

    /**
     * 监听物品点击事件（防止玩家使用违禁物品）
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
        ItemStack item = event.getCurrentItem();
        if (item != null && bannedItemsManager.isBannedItem(item)) {
            event.setCancelled(true);
            item.setAmount(0);
            notifyPlayer(player, item);
            logRemoval(player, item);
        }
    }

    /**
     * 检查并移除玩家背包中的违禁物品
     */
    public void checkAndRemoveBannedItems(Player player) {
        if (isAdmin(player)) {
            return;
        }
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            ItemStack item = player.getInventory().getItem(i);
            if (item != null && bannedItemsManager.isBannedItem(item)) {
                player.getInventory().setItem(i, null);
                notifyPlayer(player, item);
                logRemoval(player, item);
            }
        }
        // 检查副手
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (offhand != null && bannedItemsManager.isBannedItem(offhand)) {
            player.getInventory().setItemInOffHand(null);
            notifyPlayer(player, offhand);
            logRemoval(player, offhand);
        }
    }

    /**
     * 检查玩家是否为管理员
     */
    private boolean isAdmin(Player player) {
        if (player == null) return false;
        return player.isOp() || player.hasPermission("orcak.banneditem.bypass");
    }

    /**
     * 通知玩家物品被移除
     */
    private void notifyPlayer(Player player, ItemStack item) {
        if (!shouldNotifyPlayer() || player == null) {
            return;
        }
        String message = getNotifyMessage().replace("%item%", item.getType().name());
        message = message.replace('&', '§');
        player.sendMessage(message);
    }

    /**
     * 记录移除日志
     */
    private void logRemoval(Player player, ItemStack item) {
        if (!shouldLogRemoval()) {
            return;
        }
        plugin.getLogger().warning(String.format(
                "[违禁物品] 玩家 %s 的违禁物品被移除: %s",
                player.getName(), item.getType().name()));
    }

    /**
     * 是否启用违禁物品检测
     */
    private boolean isEnabled() {
        return configManager.getConfig().getBoolean("banned-items.enabled", true);
    }

    /**
     * 是否通知玩家
     */
    private boolean shouldNotifyPlayer() {
        return configManager.getConfig().getBoolean("banned-items.notify-player", true);
    }

    /**
     * 获取通知消息
     */
    private String getNotifyMessage() {
        return configManager.getConfig().getString("banned-items.notify-message",
                "&c你的物品 %item% 已被移除（违禁物品）");
    }

    /**
     * 是否记录日志
     */
    private boolean shouldLogRemoval() {
        return configManager.getConfig().getBoolean("banned-items.log-removal", true);
    }
}