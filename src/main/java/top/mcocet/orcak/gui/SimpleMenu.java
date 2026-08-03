
package top.mcocet.orcak.gui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 简易菜单框架 - 基于Bukkit原生Inventory API
 */
public class SimpleMenu implements InventoryHolder {

    private final String title;
    private final int size;
    private final Map<Integer, SimpleMenuItem> items;
    private Inventory inventory;
    private Consumer<InventoryClickEvent> globalClickHandler;
    private Runnable openHandler;
    private Runnable closeHandler;

    public SimpleMenu(String title, int rows) {
        this.title = title;
        this.size = rows * 9;
        this.items = new HashMap<>();
    }

    public SimpleMenu setItem(int slot, SimpleMenuItem item) {
        if (slot >= 0 && slot < size) {
            items.put(slot, item);
        }
        return this;
    }

    public SimpleMenu setItem(int row, int col, SimpleMenuItem item) {
        return setItem(row * 9 + col, item);
    }

    public SimpleMenu fillBorder(SimpleMenuItem item) {
        int rows = size / 9;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < 9; col++) {
                if (row == 0 || row == rows - 1 || col == 0 || col == 8) {
                    int slot = row * 9 + col;
                    if (!items.containsKey(slot)) {
                        setItem(slot, item);
                    }
                }
            }
        }
        return this;
    }

    public SimpleMenu fillEmpty(SimpleMenuItem item) {
        for (int i = 0; i < size; i++) {
            if (!items.containsKey(i)) {
                setItem(i, item);
            }
        }
        return this;
    }

    public SimpleMenu onGlobalClick(Consumer<InventoryClickEvent> handler) {
        this.globalClickHandler = handler;
        return this;
    }

    public SimpleMenu onOpen(Runnable handler) {
        this.openHandler = handler;
        return this;
    }

    public SimpleMenu onClose(Runnable handler) {
        this.closeHandler = handler;
        return this;
    }

    public void open(Player player) {
        inventory = Bukkit.createInventory(this, size, title);
        for (Map.Entry<Integer, SimpleMenuItem> entry : items.entrySet()) {
            inventory.setItem(entry.getKey(), entry.getValue().getItemStack());
        }
        player.openInventory(inventory);
        if (openHandler != null) {
            openHandler.run();
        }
    }

    public void handleClick(InventoryClickEvent event) {
        if (globalClickHandler != null) {
            globalClickHandler.accept(event);
        }

        SimpleMenuItem item = items.get(event.getSlot());
        if (item != null && item.getClickHandler() != null) {
            item.getClickHandler().accept(event);
        }
    }

    public SimpleMenuItem getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public String getTitle() {
        return title;
    }

    public int getSize() {
        return size;
    }

    public Runnable getCloseHandler() {
        return closeHandler;
    }
}
