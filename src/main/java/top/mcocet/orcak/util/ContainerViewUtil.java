package top.mcocet.orcak.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import top.mcocet.orcak.Orcak;
import top.mcocet.orcak.gui.PlayerContainerHolder;

/**
 * 打开玩家背包/末影箱快照界面；所有对目标玩家数据的读写都调度到目标玩家所属线程
 */
public final class ContainerViewUtil {

    private ContainerViewUtil() {
    }

    public static void openPlayerInventory(Orcak plugin, Player viewer, Player target) {
        TeleportUtil.runForPlayer(plugin, target, () -> {
            if (!target.isOnline()) {
                viewer.sendMessage("§c目标玩家已离线。");
                return;
            }
            ItemStack[] contents = PlayerContainerHolder.cloneAll(target.getInventory().getContents());
            ItemStack[] guiItems = new ItemStack[PlayerContainerHolder.INVENTORY_SIZE];
            for (int guiSlot = 0; guiSlot < guiItems.length; guiSlot++) {
                int playerSlot = PlayerContainerHolder.inventorySlotForGui(guiSlot);
                if (playerSlot < contents.length) {
                    guiItems[guiSlot] = contents[playerSlot];
                }
            }
            openSnapshot(plugin, viewer, target, PlayerContainerHolder.Kind.INVENTORY, guiItems, "§8[背包] " + target.getName());
        });
    }

    public static void openEnderChestSnapshot(Orcak plugin, Player viewer, Player target) {
        TeleportUtil.runForPlayer(plugin, target, () -> {
            if (!target.isOnline()) {
                viewer.sendMessage("§c目标玩家已离线。");
                return;
            }
            ItemStack[] contents = PlayerContainerHolder.cloneAll(target.getEnderChest().getContents());
            ItemStack[] guiItems = new ItemStack[PlayerContainerHolder.ENDER_CHEST_SIZE];
            for (int guiSlot = 0; guiSlot < guiItems.length && guiSlot < contents.length; guiSlot++) {
                guiItems[guiSlot] = contents[guiSlot];
            }
            openSnapshot(plugin, viewer, target, PlayerContainerHolder.Kind.ENDER_CHEST, guiItems, "§8[末影箱] " + target.getName());
        });
    }

    public static void openOwnEnderChest(Orcak plugin, Player player) {
        TeleportUtil.runForPlayer(plugin, player, () -> {
            if (player.isOnline()) {
                player.openInventory(player.getEnderChest());
            }
        });
    }

    private static void openSnapshot(Orcak plugin, Player viewer, Player target,
                                     PlayerContainerHolder.Kind kind, ItemStack[] guiItems, String title) {
        TeleportUtil.runForPlayer(plugin, viewer, () -> {
            if (!viewer.isOnline()) {
                return;
            }
            if (!target.isOnline()) {
                viewer.sendMessage("§c目标玩家已离线。");
                return;
            }
            PlayerContainerHolder holder = new PlayerContainerHolder(target.getUniqueId(), target.getName(), kind, guiItems);
            Component componentTitle = LegacyComponentSerializer.legacySection().deserialize(title);
            Inventory inventory = Bukkit.createInventory(holder, guiItems.length, componentTitle);
            holder.setInventory(inventory);
            inventory.setContents(PlayerContainerHolder.cloneAll(guiItems));
            viewer.openInventory(inventory);
        });
    }
}
