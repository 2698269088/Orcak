package top.mcocet.orcak.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/**
 * 用于承载玩家背包/末影箱快照界面的 InventoryHolder
 */
public class PlayerContainerHolder implements InventoryHolder {

    public enum Kind {
        INVENTORY,
        ENDER_CHEST
    }

    public static final int INVENTORY_SIZE = 36;
    public static final int ENDER_CHEST_SIZE = 27;

    private final UUID targetId;
    private final String targetName;
    private final Kind kind;
    private final ItemStack[] lastSynced;
    private Inventory inventory;
    private boolean offlineNotified;

    public PlayerContainerHolder(UUID targetId, String targetName, Kind kind, ItemStack[] initialItems) {
        this.targetId = targetId;
        this.targetName = targetName;
        this.kind = kind;
        this.lastSynced = cloneAll(initialItems);
    }

    /**
     * 界面槽位对应的玩家背包槽位：0-26 对应主背包 9-35，27-35 对应快捷栏 0-8
     */
    public static int inventorySlotForGui(int guiSlot) {
        return guiSlot < 27 ? guiSlot + 9 : guiSlot - 27;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public String getTargetName() {
        return targetName;
    }

    public Kind getKind() {
        return kind;
    }

    public int getSize() {
        return lastSynced.length;
    }

    public int targetSlotForGui(int guiSlot) {
        if (kind == Kind.INVENTORY) {
            return inventorySlotForGui(guiSlot);
        }
        return guiSlot;
    }

    public synchronized ItemStack[] getLastSynced() {
        return cloneAll(lastSynced);
    }

    public synchronized void updateLastSynced(ItemStack[] items) {
        ItemStack[] cloned = cloneAll(items);
        System.arraycopy(cloned, 0, lastSynced, 0, Math.min(cloned.length, lastSynced.length));
    }

    public synchronized boolean markOfflineNotified() {
        if (offlineNotified) {
            return false;
        }
        offlineNotified = true;
        return true;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    public static ItemStack cloneItem(ItemStack item) {
        return item == null ? null : item.clone();
    }

    public static ItemStack[] cloneAll(ItemStack[] items) {
        if (items == null) {
            return new ItemStack[0];
        }
        ItemStack[] result = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) {
            result[i] = cloneItem(items[i]);
        }
        return result;
    }
}
