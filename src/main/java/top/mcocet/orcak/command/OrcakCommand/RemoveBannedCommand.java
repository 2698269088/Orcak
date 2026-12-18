package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;

/**
 * /orcak removebanned <索引> - 移除违禁物品列表中的指定物品
 */
public class RemoveBannedCommand implements SubCommand {

    @Override
    public String name() {
        return "removebanned";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.banneditem")) {
            context.sendNoPermission(sender);
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak removebanned <索引>");
            sender.sendMessage("§7使用 /orcak listbanned 查看所有违禁物品及其索引");
            return true;
        }

        int index;
        try {
            index = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            sender.sendMessage("§c索引必须为数字！");
            return true;
        }

        ItemStack removedItem = context.getPlugin().getBannedItemsManager().removeBannedItem(index);
        if (removedItem != null) {
            sender.sendMessage("§a已从违禁物品列表中移除: §f" + removedItem.getType().name());
            context.getPlugin().getLogger().info("[违禁物品] " + sender.getName() + " 移除了违禁物品: " + removedItem.getType().name());
        } else {
            sender.sendMessage("§c无效的索引！范围: 0 - " + (context.getPlugin().getBannedItemsManager().getBannedItemCount() - 1));
        }
        return true;
    }
}
