package top.mcocet.orcak.listener;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.WorldLoadEvent;
import top.mcocet.orcak.Orcak;
import top.mcocet.orcak.util.ChunkBatchScanner;
import top.mcocet.orcak.util.ConfigManager;
import top.mcocet.orcak.util.EntityFilter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 区块实体数量限制监听器
 * 限制单个区块内的生物和实体数量，防止服务器卡顿
 */
public class ChunkEntityLimitListener implements Listener {

    private final Orcak plugin;
    private final ConfigManager configManager;
    private final ChunkBatchScanner scanner;
    private final AtomicBoolean taskStarted = new AtomicBoolean(false);

    public ChunkEntityLimitListener(Orcak plugin, ConfigManager configManager) {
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
     * 监听生物生成事件
     * 如果区块已达到生物数量上限或实体总数上限，则阻止新生成
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        if (!isLimitEnabled()) {
            return;
        }

        LivingEntity entity = event.getEntity();
        Chunk chunk = entity.getLocation().getChunk();

        if (isMobLimitExceeded(chunk, entity)) {
            event.setCancelled(true);
            if (shouldLogCleanup()) {
                plugin.getLogger().info("阻止生物生成：区块 [" + chunk.getX() + ", " + chunk.getZ() + "] 已达到最大生物数量限制 (" + getMaxMobs() + ")");
            }
            return;
        }
        if (isEntityLimitExceeded(chunk, entity)) {
            event.setCancelled(true);
            if (shouldLogCleanup()) {
                plugin.getLogger().info("阻止生物生成：区块 [" + chunk.getX() + ", " + chunk.getZ() + "] 已达到最大实体数量限制 (" + getMaxEntities() + ")");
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
     * 检查并清理区块中的实体
     */
    private void checkAndCleanChunk(Chunk chunk) {
        if (!isLimitEnabled()) {
            return;
        }
        cleanMobsInChunk(chunk);
        cleanEntitiesInChunk(chunk);
    }

    /**
     * 清理区块中的生物（如果超过限制），跳过受保护实体，优先清理存活时间最长的
     */
    private void cleanMobsInChunk(Chunk chunk) {
        int maxMobs = getMaxMobs();
        List<Entity> mobs = new ArrayList<>();

        for (Entity entity : chunk.getEntities()) {
            if (entity instanceof LivingEntity && !EntityFilter.isProtected(entity)) {
                mobs.add(entity);
            }
        }

        if (mobs.size() <= maxMobs) {
            return;
        }

        int toRemove = mobs.size() - maxMobs;
        mobs.sort(Comparator.comparingInt(Entity::getTicksLived).reversed());

        for (Entity entity : mobs) {
            if (toRemove <= 0) {
                break;
            }
            if (entity != null && !entity.isDead()) {
                entity.remove();
                toRemove--;
                if (shouldLogCleanup()) {
                    plugin.getLogger().info("清理生物：" + entity.getType() + " 在区块 [" +
                        chunk.getX() + ", " + chunk.getZ() + "]");
                }
            }
        }
    }

    /**
     * 清理区块中的实体总数（如果超过限制），跳过受保护实体
     */
    private void cleanEntitiesInChunk(Chunk chunk) {
        int maxEntities = getMaxEntities();
        List<Entity> candidates = new ArrayList<>();
        int totalEntities = 0;

        for (Entity entity : chunk.getEntities()) {
            if (entity instanceof Player) {
                continue;
            }
            totalEntities++;
            if (!EntityFilter.isProtected(entity)) {
                candidates.add(entity);
            }
        }

        if (totalEntities <= maxEntities) {
            return;
        }

        int toRemove = totalEntities - maxEntities;
        // 优先清理经验球，其次是凋落物，再次是其他实体；同类按存活时间从长到短
        candidates.sort(Comparator
            .comparingInt(ChunkEntityLimitListener::removalPriority)
            .thenComparing(Comparator.comparingInt(Entity::getTicksLived).reversed()));

        for (Entity entity : candidates) {
            if (toRemove <= 0) {
                break;
            }
            if (entity != null && !entity.isDead()) {
                entity.remove();
                toRemove--;
                if (shouldLogCleanup()) {
                    plugin.getLogger().info("清理实体：" + entity.getType() + " 在区块 [" +
                        chunk.getX() + ", " + chunk.getZ() + "]");
                }
            }
        }
    }

    private static int removalPriority(Entity entity) {
        if (entity instanceof ExperienceOrb) {
            return 0;
        }
        if (entity instanceof Item) {
            return 1;
        }
        if (entity instanceof LivingEntity) {
            return 2;
        }
        return 3;
    }

    /**
     * 检查区块是否超过生物限制（统计时不包含正在生成的实体本身）
     */
    private boolean isMobLimitExceeded(Chunk chunk, Entity spawningEntity) {
        int maxMobs = getMaxMobs();
        int mobCount = 0;

        for (Entity entity : chunk.getEntities()) {
            if (entity.equals(spawningEntity)) {
                continue;
            }
            if (entity instanceof LivingEntity && !(entity instanceof Player)) {
                mobCount++;
                if (mobCount >= maxMobs) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 检查区块是否超过实体总数限制（统计时不包含正在生成的实体本身）
     */
    private boolean isEntityLimitExceeded(Chunk chunk, Entity spawningEntity) {
        int maxEntities = getMaxEntities();
        int entityCount = 0;

        for (Entity entity : chunk.getEntities()) {
            if (entity.equals(spawningEntity) || entity instanceof Player) {
                continue;
            }
            entityCount++;
            if (entityCount >= maxEntities) {
                return true;
            }
        }
        return false;
    }

    private boolean isLimitEnabled() {
        return configManager.getConfig().getBoolean("chunk-entity-limits.enabled", false);
    }

    private int getMaxMobs() {
        return Math.max(1, configManager.getConfig().getInt("chunk-entity-limits.max-mobs", 20));
    }

    private int getMaxEntities() {
        return Math.max(1, configManager.getConfig().getInt("chunk-entity-limits.max-entities", 100));
    }

    private int getCheckInterval() {
        return Math.max(1, configManager.getConfig().getInt("chunk-entity-limits.check-interval", 20));
    }

    private boolean shouldLogCleanup() {
        return configManager.getConfig().getBoolean("chunk-entity-limits.log-cleanup", false);
    }
}
