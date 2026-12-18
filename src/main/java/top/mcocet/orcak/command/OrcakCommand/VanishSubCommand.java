package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * /orcak vanish - 切换隐身状态
 */
public class VanishSubCommand implements SubCommand {

    @Override
    public String name() {
        return "vanish";
    }

    @Override
    public String permission() {
        return "orcak.command.vanish";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return true;
        }
        Player player = (Player) sender;
        boolean vanished = context.getPlugin().getVanishManager().toggle(player);
        if (vanished) {
            player.sendMessage("§a你已进入隐身状态，其他玩家无法看到你。");
        } else {
            player.sendMessage("§e你已退出隐身状态，其他玩家现在可以看到你。");
        }
        return true;
    }
}
