package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * /orcak addbanned - 将手中物品添加到违禁物品列表
 */
public class AddBannedCommand implements SubCommand {

    @Override
    public String name() {
        return "addbanned";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.banneditem")) {
            context.sendNoPermission(sender);
            return true;
        }
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return true;
        }

        Player player = (Player) sender;
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item == null || item.getType() == Material.AIR) {
            sender.sendMessage("§c请手持要添加的物品！");
            return true;
        }

        boolean success = context.getPlugin().getBannedItemsManager().addBannedItem(item);
        if (success) {
            sender.sendMessage("§a已将物品 §f" + item.getType().name() + " §a添加到违禁物品列表！");
            context.getPlugin().getLogger().info("[违禁物品] " + sender.getName() + " 添加了违禁物品: " + item.getType().name());
        } else {
            sender.sendMessage("§c该物品已在违禁物品列表中！");
        }
        return true;
    }
}
