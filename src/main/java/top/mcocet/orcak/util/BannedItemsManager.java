package top.mcocet.orcak.util;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;
import org.yaml.snakeyaml.external.biz.base64Coder.Base64Coder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * 违禁物品管理器
 * 使用单独的文件存储违禁物品列表
 */
public class BannedItemsManager {

    private final JavaPlugin plugin;
    private FileConfiguration config;
    private File configFile;
    private final ReadWriteLock configLock = new ReentrantReadWriteLock();

    private static final String FILE_NAME = "banned-items.yml";
    // 防止损坏或恶意超大 NBT 在主线程/区域线程中反复解析
    private static final int MAX_BASE64_LENGTH = 512 * 1024;

    // 运行期只读取解析后的快照，避免每次检查物品都反序列化 NBT
    private volatile List<ItemStack> cachedBannedItems = List.of();

    public BannedItemsManager(JavaPlugin plugin) {
        this.plugin = plugin;
        loadConfig();
    }

    /**
     * 加载配置文件
     */
    public void loadConfig() {
        configLock.writeLock().lock();
        try {
            configFile = new File(plugin.getDataFolder(), FILE_NAME);

            if (!configFile.exists()) {
                // 创建默认配置文件
                try {
                    configFile.createNewFile();
                    config = new YamlConfiguration();
                    config.set("items", new ArrayList<String>());
                    saveConfig();
                    plugin.getLogger().info("已创建默认违禁物品配置文件");
                } catch (IOException e) {
                    plugin.getLogger().severe("无法创建违禁物品配置文件: " + e.getMessage());
                    config = new YamlConfiguration();
                }
            } else {
                try {
                    config = YamlConfiguration.loadConfiguration(configFile);
                    plugin.getLogger().info("违禁物品配置文件加载成功");
                } catch (Exception e) {
                    plugin.getLogger().severe("违禁物品配置文件加载失败: " + e.getMessage());
                    config = new YamlConfiguration();
                }
            }

            rebuildCacheAndCleanup();
        } finally {
            configLock.writeLock().unlock();
        }
    }

    /**
     * 重新解析违禁物品，并将超大数据还原为不带 NBT 的原版物品。
     * 必须在写锁内调用。
     */
    private void rebuildCacheAndCleanup() {
        List<String> rawItems = config.getStringList("items");
        List<String> validItems = new ArrayList<>();
        List<ItemStack> loadedItems = new ArrayList<>();
        boolean changed = false;

        for (String base64 : rawItems) {
            if (base64 == null || base64.isBlank()) {
                changed = true;
                continue;
            }

            boolean oversized = base64.length() > MAX_BASE64_LENGTH;
            ItemStack item = oversized ? base64ToVanillaItem(base64) : base64ToItem(base64);
            if (item == null || item.getType() == org.bukkit.Material.AIR) {
                plugin.getLogger().warning("违禁物品配置包含无法解析的物品，已跳过并清理");
                changed = true;
                continue;
            }

            if (oversized) {
                try {
                    String sanitized = itemToBase64(item);
                    validItems.add(sanitized);
                    loadedItems.add(item);
                    changed = true;
                    plugin.getLogger().warning("违禁物品配置中的超大 NBT 已移除，已还原为原版物品: "
                        + item.getType().name());
                } catch (RuntimeException e) {
                    plugin.getLogger().warning("超大违禁物品无法还原为原版物品，已跳过: " + e.getMessage());
                    changed = true;
                }
            } else {
                validItems.add(base64);
                loadedItems.add(item);
            }
        }

        cachedBannedItems = List.copyOf(loadedItems);

        if (changed) {
            config.set("items", validItems);
            saveConfig();
            plugin.getLogger().warning("已清理违禁物品配置，剩余 " + validItems.size() + " 条");
        }
    }

    /**
     * 获取违禁物品列表
     */
    public List<ItemStack> getBannedItems() {
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : cachedBannedItems) {
            items.add(item.clone());
        }
        return items;
    }

    /**
     * 添加违禁物品
     */
    public boolean addBannedItem(ItemStack item) {
        configLock.writeLock().lock();
        try {
            String itemBase64 = itemToBase64(item);
            List<String> items = config.getStringList("items");

            // 只与内存快照比较，不在写锁内重复解析 Base64/NBT
            for (ItemStack existingItem : cachedBannedItems) {
                if (isSimilarItem(item, existingItem)) {
                    return false;
                }
            }

            items.add(itemBase64);
            config.set("items", items);
            saveConfig();
            rebuildCacheAndCleanup();
            return true;
        } finally {
            configLock.writeLock().unlock();
        }
    }

    /**
     * 移除违禁物品（按索引）
     */
    public ItemStack removeBannedItem(int index) {
        configLock.writeLock().lock();
        try {
            List<String> items = config.getStringList("items");
            if (index < 0 || index >= items.size()) {
                return null;
            }
            ItemStack removedItem = index < cachedBannedItems.size()
                ? cachedBannedItems.get(index).clone() : null;
            items.remove(index);
            config.set("items", items);
            saveConfig();
            rebuildCacheAndCleanup();
            return removedItem;
        } finally {
            configLock.writeLock().unlock();
        }
    }

    /**
     * 检查物品是否为违禁物品
     */
    public boolean isBannedItem(ItemStack item) {
        if (item == null || item.getType() == org.bukkit.Material.AIR) {
            return false;
        }
        for (ItemStack bannedItem : cachedBannedItems) {
            if (isSimilarItem(item, bannedItem)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 获取违禁物品数量
     */
    public int getBannedItemCount() {
        return cachedBannedItems.size();
    }

    /**
     * 获取指定索引的违禁物品
     */
    public ItemStack getBannedItem(int index) {
        if (index < 0 || index >= cachedBannedItems.size()) {
            return null;
        }
        return cachedBannedItems.get(index).clone();
    }

    /**
     * 比较两个物品是否相似（类型和NBT都相同）
     */
    private boolean isSimilarItem(ItemStack item1, ItemStack item2) {
        if (item1 == null || item2 == null) {
            return false;
        }
        if (item1.getType() != item2.getType()) {
            return false;
        }
        org.bukkit.inventory.meta.ItemMeta meta1 = item1.getItemMeta();
        org.bukkit.inventory.meta.ItemMeta meta2 = item2.getItemMeta();
        if (meta1 == null && meta2 == null) {
            return true;
        }
        if (meta1 == null || meta2 == null) {
            return false;
        }
        return meta1.equals(meta2);
    }

    /**
     * 将物品转换为Base64字符串（包含NBT）
     */
    public static String itemToBase64(ItemStack item) {
        try {
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            BukkitObjectOutputStream dataOutput = new BukkitObjectOutputStream(outputStream);
            dataOutput.writeObject(item);
            dataOutput.close();
            return Base64Coder.encodeLines(outputStream.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException("无法将物品转换为Base64", e);
        }
    }

    /**
     * 从Base64字符串还原物品
     */
    public static ItemStack base64ToItem(String base64) {
        if (base64 == null || base64.isBlank() || base64.length() > MAX_BASE64_LENGTH) {
            return null;
        }
        return readItem(base64, false);
    }

    /**
     * 只保留物品类型和数量，丢弃可能超大的 NBT/ItemMeta。
     */
    private static ItemStack base64ToVanillaItem(String base64) {
        if (base64 == null || base64.isBlank()) {
            return null;
        }
        return readItem(base64, true);
    }

    private static ItemStack readItem(String base64, boolean stripMeta) {
        try (ByteArrayInputStream inputStream = new ByteArrayInputStream(
                Base64Coder.decodeLines(base64));
             BukkitObjectInputStream dataInput = stripMeta
                 ? new SanitizingObjectInputStream(inputStream)
                 : new BukkitObjectInputStream(inputStream)) {
            Object object = dataInput.readObject();
            return object instanceof ItemStack ? (ItemStack) object : null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 在反序列化 ItemStack 前移除 meta，避免 TagParser 继续解析超大 NBT。
     */
    private static final class SanitizingObjectInputStream extends BukkitObjectInputStream {
        private SanitizingObjectInputStream(ByteArrayInputStream input) throws IOException {
            super(input);
        }

        @Override
        protected Object resolveObject(Object object) throws IOException {
            if (object instanceof Map<?, ?> map && map.containsKey("type") && map.containsKey("meta")) {
                Map<Object, Object> sanitized = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    sanitized.put(entry.getKey(), entry.getValue());
                }
                sanitized.remove("meta");
                return super.resolveObject(sanitized);
            }
            return super.resolveObject(object);
        }
    }

    /**
     * 保存配置文件
     */
    private void saveConfig() {
        if (config == null || configFile == null) {
            return;
        }
        try {
            config.save(configFile);
        } catch (IOException e) {
            plugin.getLogger().severe("无法保存违禁物品配置文件: " + e.getMessage());
        }
    }
}