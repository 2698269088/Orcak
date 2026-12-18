package top.mcocet.orcak.listener;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import top.mcocet.orcak.Orcak;
import top.mcocet.orcak.gui.PlayerContainerHolder;
import top.mcocet.orcak.util.TeleportUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * 监听玩家背包/末影箱快照界面的变更，并将差异同步回目标玩家
 */
public class ContainerViewListener implements Listener {

    private final Orcak plugin;

    public ContainerViewListener(Orcak plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof PlayerContainerHolder)) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player viewer = (Player) event.getWhoClicked();
        InventoryView view = event.getView();
        // 点击动作在事件结束后才真正执行，延后 1 tick 再读取界面内容
        TeleportUtil.runForPlayerDelayed(plugin, viewer, () -> syncHolder(view), 1L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof PlayerContainerHolder)) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player viewer = (Player) event.getWhoClicked();
        InventoryView view = event.getView();
        TeleportUtil.runForPlayerDelayed(plugin, viewer, () -> syncHolder(view), 1L);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        InventoryView view = event.getView();
        if (!(view.getTopInventory().getHolder() instanceof PlayerContainerHolder)) {
            return;
        }
        syncHolder(view);
    }

    private void syncHolder(InventoryView view) {
        Inventory top = view.getTopInventory();
        if (!(top.getHolder() instanceof PlayerContainerHolder)) {
            return;
        }
        PlayerContainerHolder holder = (PlayerContainerHolder) top.getHolder();
        ItemStack[] current = PlayerContainerHolder.cloneAll(top.getContents());
        ItemStack[] previous = holder.getLastSynced();
        int size = Math.min(current.length, previous.length);

        List<SlotChange> changes = new ArrayList<>();
        for (int guiSlot = 0; guiSlot < size; guiSlot++) {
            ItemStack now = current[guiSlot];
            ItemStack before = previous[guiSlot];
            if (!itemsEqual(now, before)) {
                changes.add(new SlotChange(holder.targetSlotForGui(guiSlot), PlayerContainerHolder.cloneItem(now)));
            }
        }
        holder.updateLastSynced(current);

        if (changes.isEmpty()) {
            return;
        }

        Player target = Bukkit.getPlayer(holder.getTargetId());
        if (target == null || !target.isOnline()) {
            if (eventViewer(view) instanceof Player && holder.markOfflineNotified()) {
                ((Player) eventViewer(view)).sendMessage("§e目标玩家已离线，界面中的更改未保存。");
            }
            return;
        }

        TeleportUtil.runForPlayer(plugin, target, () -> {
            if (!target.isOnline()) {
                return;
            }
            for (SlotChange change : changes) {
                if (holder.getKind() == PlayerContainerHolder.Kind.INVENTORY) {
                    target.getInventory().setItem(change.slot, change.item);
                } else {
                    target.getEnderChest().setItem(change.slot, change.item);
                }
            }
        });
    }

    private Object eventViewer(InventoryView view) {
        return view.getPlayer();
    }

    private static boolean itemsEqual(ItemStack first, ItemStack second) {
        if (first == null && second == null) {
            return true;
        }
        if (first == null || second == null) {
            return false;
        }
        return first.isSimilar(second) && first.getAmount() == second.getAmount();
    }

    private static final class SlotChange {
        private final int slot;
        private final ItemStack item;

        private SlotChange(int slot, ItemStack item) {
            this.slot = slot;
            this.item = item;
        }
    }
}
