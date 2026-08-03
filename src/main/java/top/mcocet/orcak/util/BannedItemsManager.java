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
import java.util.List;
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
        } finally {
            configLock.writeLock().unlock();
        }
    }

    /**
     * 获取违禁物品列表
     */
    public List<ItemStack> getBannedItems() {
        configLock.readLock().lock();
        try {
            List<String> base64List = config.getStringList("items");
            List<ItemStack> items = new ArrayList<>();
            for (String base64 : base64List) {
                ItemStack item = base64ToItem(base64);
                if (item != null) {
                    items.add(item);
                }
            }
            return items;
        } finally {
            configLock.readLock().unlock();
        }
    }

    /**
     * 添加违禁物品
     */
    public boolean addBannedItem(ItemStack item) {
        configLock.writeLock().lock();
        try {
            String itemBase64 = itemToBase64(item);
            List<String> items = config.getStringList("items");

            // 检查是否已存在
            for (String existingBase64 : items) {
                ItemStack existingItem = base64ToItem(existingBase64);
                if (existingItem != null && isSimilarItem(item, existingItem)) {
                    return false;
                }
            }

            items.add(itemBase64);
            config.set("items", items);
            saveConfig();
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
            String removedBase64 = items.remove(index);
            config.set("items", items);
            saveConfig();
            return base64ToItem(removedBase64);
        } finally {
            configLock.writeLock().unlock();
        }
    }

    /**
     * 检查物品是否为违禁物品
     */
    public boolean isBannedItem(ItemStack item) {
        configLock.readLock().lock();
        try {
            if (item == null || item.getType() == org.bukkit.Material.AIR) {
                return false;
            }
            List<String> bannedItems = config.getStringList("items");
            for (String bannedBase64 : bannedItems) {
                ItemStack bannedItem = base64ToItem(bannedBase64);
                if (bannedItem != null && isSimilarItem(item, bannedItem)) {
                    return true;
                }
            }
            return false;
        } finally {
            configLock.readLock().unlock();
        }
    }

    /**
     * 获取违禁物品数量
     */
    public int getBannedItemCount() {
        configLock.readLock().lock();
        try {
            return config.getStringList("items").size();
        } finally {
            configLock.readLock().unlock();
        }
    }

    /**
     * 获取指定索引的违禁物品
     */
    public ItemStack getBannedItem(int index) {
        configLock.readLock().lock();
        try {
            List<String> items = config.getStringList("items");
            if (index < 0 || index >= items.size()) {
                return null;
            }
            return base64ToItem(items.get(index));
        } finally {
            configLock.readLock().unlock();
        }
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
        try {
            ByteArrayInputStream inputStream = new ByteArrayInputStream(Base64Coder.decodeLines(base64));
            BukkitObjectInputStream dataInput = new BukkitObjectInputStream(inputStream);
            ItemStack item = (ItemStack) dataInput.readObject();
            dataInput.close();
            return item;
        } catch (Exception e) {
            return null;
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