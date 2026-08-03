package top.mcocet.orcak.gui;

import org.bukkit.Material;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * 简易菜单项 - 用于构建GUI中的按钮
 */
public class SimpleMenuItem {

    private ItemStack itemStack;
    private Consumer<InventoryClickEvent> clickHandler;

    public SimpleMenuItem(Material material, String displayName, String... lore) {
        this.itemStack = createItem(material, displayName, lore != null ? Arrays.asList(lore) : null);
    }

    public SimpleMenuItem(Material material, String displayName, List<String> lore) {
        this.itemStack = createItem(material, displayName, lore);
    }

    public SimpleMenuItem(ItemStack itemStack) {
        this.itemStack = itemStack.clone();
    }

    private ItemStack createItem(Material material, String displayName, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (displayName != null) {
                meta.setDisplayName(displayName);
            }
            if (lore != null && !lore.isEmpty()) {
                meta.setLore(lore);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    public SimpleMenuItem onClick(Consumer<InventoryClickEvent> handler) {
        this.clickHandler = handler;
        return this;
    }

    public SimpleMenuItem amount(int amount) {
        itemStack.setAmount(amount);
        return this;
    }

    public SimpleMenuItem glowing(boolean glowing) {
        ItemMeta meta = itemStack.getItemMeta();
        if (meta != null) {
            if (glowing) {
                meta.addEnchant(org.bukkit.enchantments.Enchantment.LURE, 1, true);
                meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
            }
            itemStack.setItemMeta(meta);
        }
        return this;
    }

    public ItemStack getItemStack() {
        return itemStack.clone();
    }

    public Consumer<InventoryClickEvent> getClickHandler() {
        return clickHandler;
    }
}
