package top.mcocet.orcak.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.InventoryHolder;

/**
 * GUI事件监听器 - 处理菜单点击和关闭事件
 */
public class GuiListener implements Listener {

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof SimpleMenu)) {
            return;
        }

        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }

        // 只有顶部菜单槽位可以触发菜单动作，玩家背包点击只取消、不分发
        if (event.getClickedInventory() == null
            || !event.getClickedInventory().equals(event.getInventory())
            || event.getRawSlot() < 0
            || event.getRawSlot() >= event.getInventory().getSize()) {
            return;
        }

        SimpleMenu menu = (SimpleMenu) holder;
        menu.handleClick(event);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof SimpleMenu)) {
            return;
        }

        SimpleMenu menu = (SimpleMenu) holder;
        if (menu.getCloseHandler() != null) {
            menu.getCloseHandler().run();
        }
    }
}
