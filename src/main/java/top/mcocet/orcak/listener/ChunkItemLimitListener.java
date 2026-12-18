package top.mcocet.orcak.listener;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.WorldLoadEvent;
import top.mcocet.orcak.Orcak;
import top.mcocet.orcak.util.ChunkBatchScanner;
import top.mcocet.orcak.util.ConfigManager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 区块凋落物数量限制监听器
 * 限制单个区块内的物品实体（凋落物）数量，防止服务器卡顿和 lag
 */
public class ChunkItemLimitListener implements Listener {

    private final Orcak plugin;
    private final ConfigManager configManager;
    private final ChunkBatchScanner scanner;
    private final AtomicBoolean taskStarted = new AtomicBoolean(false);

    public ChunkItemLimitListener(Orcak plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.scanner = new ChunkBatchScanner(plugin, this::isLimitEnabled, this::getCheckInterval, this::checkAndCleanChunk);
        ensureTaskStarted();
    }

    private void ensureTaskStarted() {
        if (taskStarted.compareAndSet(false, true)) {
            if (plugin.isFolia()) {
                Bukkit.getGlobalRegionScheduler().runDelayed(plugin, scheduledTask -> scanner.start(), 10L);
            } else {
                Bukkit.getScheduler().runTaskLater(plugin, scanner::start, 10L);
            }
        }
    }

    /**
     * 配置重载后按新的检查间隔重启扫描任务
     */
    public void restartCheckTask() {
        if (plugin.isFolia()) {
            Bukkit.getGlobalRegionScheduler().run(plugin, scheduledTask -> scanner.start());
        } else {
            Bukkit.getScheduler().runTask(plugin, scanner::start);
        }
    }

    /**
     * 监听物品生成事件，阻止超过区块上限的新凋落物生成
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        if (!isLimitEnabled()) {
            return;
        }

        Item item = event.getEntity();
        Chunk chunk = item.getLocation().getChunk();
        if (isItemLimitExceeded(chunk, item)) {
            event.setCancelled(true);
            if (shouldLogCleanup()) {
                plugin.getLogger().info("阻止凋落物生成：区块 [" + chunk.getX() + ", " + chunk.getZ() +
                    "] 已达到最大凋落物数量限制 (" + getMaxItems() + ")");
            }
        }
    }

    /**
     * 监听区块加载事件
     */
    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        if (!isLimitEnabled()) {
            return;
        }
        checkAndCleanChunk(event.getChunk());
    }

    /**
     * 监听世界加载事件，在世界加载完成后启动定时任务
     */
    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        ensureTaskStarted();
    }

    /**
     * 检查并清理区块中的凋落物
     */
    private void checkAndCleanChunk(Chunk chunk) {
        if (!isLimitEnabled()) {
            return;
        }
        cleanItemsInChunk(chunk);
    }

    /**
     * 清理区块中的凋落物（如果超过限制）
     */
    private void cleanItemsInChunk(Chunk chunk) {
        int maxItems = getMaxItems();
        List<Item> items = new ArrayList<>();

        for (Entity entity : chunk.getEntities()) {
            if (entity instanceof Item) {
                items.add((Item) entity);
            }
        }

        if (items.size() <= maxItems) {
            return;
        }

        int toRemove = items.size() - maxItems;
        // 存活时间最长的（最旧的）优先清理；getTicksLived 由实体自身维护，跨区块移动也不受影响
        if (shouldRemoveOldest()) {
            items.sort(Comparator.comparingInt(Entity::getTicksLived).reversed());
        }

        int removedCount = 0;
        for (Item item : items) {
            if (removedCount >= toRemove) {
                break;
            }
            if (item != null && !item.isDead()) {
                item.remove();
                removedCount++;
                if (shouldLogCleanup()) {
                    plugin.getLogger().info("清理凋落物：" + item.getItemStack().getType() +
                        " x" + item.getItemStack().getAmount() + " 在区块 [" +
                        chunk.getX() + ", " + chunk.getZ() + "]");
                }
            }
        }

        if (removedCount > 0 && shouldLogCleanup()) {
            plugin.getLogger().info("区块 [" + chunk.getX() + ", " + chunk.getZ() +
                "] 共清理了 " + removedCount + " 个凋落物");
        }
    }

    /**
     * 检查区块是否超过凋落物限制（不把正在生成的实体本身计入）
     */
    private boolean isItemLimitExceeded(Chunk chunk, Item spawningItem) {
        int maxItems = getMaxItems();
        int itemCount = 0;

        for (Entity entity : chunk.getEntities()) {
            if (entity instanceof Item && !entity.equals(spawningItem)) {
                itemCount++;
                if (itemCount >= maxItems) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isLimitEnabled() {
        return configManager.getConfig().getBoolean("chunk-item-limits.enabled", false);
    }

    private int getMaxItems() {
        return Math.max(1, configManager.getConfig().getInt("chunk-item-limits.max-items", 2000));
    }

    private int getCheckInterval() {
        return Math.max(1, configManager.getConfig().getInt("chunk-item-limits.check-interval", 40));
    }

    private boolean shouldRemoveOldest() {
        return configManager.getConfig().getBoolean("chunk-item-limits.remove-oldest", true);
    }

    private boolean shouldLogCleanup() {
        return configManager.getConfig().getBoolean("chunk-item-limits.log-cleanup", false);
    }
}
