package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;

/**
 * /orcak listbanned - 列出所有违禁物品
 */
public class ListBannedCommand implements SubCommand {

    @Override
    public String name() {
        return "listbanned";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.banneditem")) {
            context.sendNoPermission(sender);
            return true;
        }

        int count = context.getPlugin().getBannedItemsManager().getBannedItemCount();
        if (count == 0) {
            sender.sendMessage("§e违禁物品列表为空。");
            return true;
        }

        sender.sendMessage("§6========== §e违禁物品列表 §6==========");
        sender.sendMessage("§7共 " + count + " 个违禁物品");
        sender.sendMessage("");

        for (int i = 0; i < count; i++) {
            ItemStack item = context.getPlugin().getBannedItemsManager().getBannedItem(i);
            String itemName = item != null ? item.getType().name() : "未知物品";
            sender.sendMessage("§f[" + i + "] §7- §f" + itemName);
        }
        return true;
    }
}
