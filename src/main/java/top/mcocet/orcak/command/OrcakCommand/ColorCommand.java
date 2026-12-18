package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * /orcak color <名字颜色> [消息颜色] - 设置聊天颜色（旧版兼容命令）
 */
public class ColorCommand implements SubCommand {

    @Override
    public String name() {
        return "color";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak color <名字颜色> [消息颜色]");
            sender.sendMessage("§7示例: /orcak color &c &a (红色名字，绿色消息)");
            sender.sendMessage("§7可用颜色: &0黑, &1深蓝, &2深绿, &3深青, &4深红, &5深紫,");
            sender.sendMessage("§7          &6金黄, &7灰, &8深灰, &9蓝, &a绿, &b青,");
            sender.sendMessage("§7          &c红, &d粉, &e黄, &f白");
            return true;
        }

        Player player = (Player) sender;
        String nameColor = args[1];
        String messageColor = args.length >= 3 ? args[2] : null;

        if (!isValidColorCode(nameColor)) {
            sender.sendMessage("§c无效的名字颜色代码: " + nameColor);
            return true;
        }
        if (messageColor != null && !isValidColorCode(messageColor)) {
            sender.sendMessage("§c无效的消息颜色代码: " + messageColor);
            return true;
        }

        boolean success = context.getDatabaseManager().setPlayerChatColor(
            player.getUniqueId(), player.getName(), nameColor, messageColor);

        if (success) {
            sender.sendMessage("§a聊天颜色设置成功！");
            sender.sendMessage("§7名字颜色: " + translateColorCodes(nameColor) + player.getName());
            if (messageColor != null) {
                sender.sendMessage("§7消息颜色: " + translateColorCodes(messageColor) + "这是一条测试消息");
            }
        } else {
            sender.sendMessage("§c设置失败，请重试。");
        }
        return true;
    }

    private boolean isValidColorCode(String code) {
        if (code == null || code.length() != 2) {
            return false;
        }
        return code.charAt(0) == '&' && "0123456789aAbBcCdDeEfF".indexOf(code.charAt(1)) != -1;
    }

    private String translateColorCodes(String text) {
        if (text == null) return "";
        return text.replace('&', '§');
    }

    @Override
    public List<String> tabComplete(CommandContext context, CommandSender sender, String[] args) {
        if (args.length == 2 || args.length == 3) {
            return context.colorCodeCompletions(args[args.length - 1]);
        }
        return new ArrayList<>();
    }
}
