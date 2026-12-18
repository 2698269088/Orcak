package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import top.mcocet.orcak.util.PlayerStats;

import java.util.List;

/**
 * /orcak say <玩家> <消息> - 以指定玩家名义发送消息
 */
public class SayCommand implements SubCommand {

    @Override
    public String name() {
        return "say";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.say")) {
            context.sendNoPermission(sender);
            return true;
        }

        if (args.length < 3) {
            sender.sendMessage("§c用法: /orcak say <玩家> <消息>");
            return true;
        }

        String playerName = args[1];
        OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerName);
        if (!offlinePlayer.hasPlayedBefore()) {
            sender.sendMessage("§c未找到玩家：" + playerName);
            return true;
        }

        StringBuilder messageBuilder = new StringBuilder();
        for (int i = 2; i < args.length; i++) {
            if (i > 2) {
                messageBuilder.append(" ");
            }
            messageBuilder.append(args[i]);
        }
        String message = messageBuilder.toString();

        PlayerStats stats = context.getDatabaseManager().getPlayerStats(offlinePlayer.getUniqueId());
        String nameColor = stats != null ? stats.getNameColor() : "&f";
        String messageColor = stats != null ? stats.getMessageColor() : "&7";

        String formattedMessage = "<" + translateColorCodes(nameColor) + playerName + "§r>" +
            translateColorCodes(messageColor) + " " + message;

        Bukkit.broadcastMessage(formattedMessage);

        context.getPlugin().getLogger().info("[SAY] " + sender.getName() + " 以 " + playerName + " 的名义发送: " + message);
        return true;
    }

    private String translateColorCodes(String text) {
        return text == null ? "" : text.replace('&', '§');
    }

    @Override
    public List<String> tabComplete(CommandContext context, CommandSender sender, String[] args) {
        if (args.length == 2) {
            return context.onlinePlayerNames(args[1]);
        }
        return List.of();
    }
}
