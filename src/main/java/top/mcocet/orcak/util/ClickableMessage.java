package top.mcocet.orcak.util;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.entity.Player;

/**
 * 可点击聊天消息构建工具
 * 使用 BungeeCord Chat API 创建带有点击事件的消息
 */
public class ClickableMessage {

    /**
     * 发送带同意/拒绝按钮的投票消息
     * @param player 目标玩家
     * @param message 提示消息文本（已着色）
     * @param agreeCommand 同意命令（包含斜杠）
     * @param disagreeCommand 拒绝命令（包含斜杠）
     * @param agreeHover 同意按钮悬停提示
     * @param disagreeHover 拒绝按钮悬停提示
     */
    public static void sendVoteMessage(Player player, String message,
                                       String agreeCommand, String disagreeCommand,
                                       String agreeHover, String disagreeHover) {
        // 发送提示消息
        player.sendMessage(message);

        // 创建同意按钮
        TextComponent agreeButton = new TextComponent("§a[同意]");
        agreeButton.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, agreeCommand));
        agreeButton.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
            new ComponentBuilder(agreeHover).create()));

        // 创建拒绝按钮
        TextComponent denyButton = new TextComponent("§c[拒绝]");
        denyButton.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, disagreeCommand));
        denyButton.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
            new ComponentBuilder(disagreeHover).create()));

        // 发送按钮（中间用空格分隔）
        player.spigot().sendMessage(agreeButton, new TextComponent("     "), denyButton);
    }

    /**
     * 发送简单的可点击消息（只有一个按钮）
     * @param player 目标玩家
     * @param message 消息文本
     * @param buttonText 按钮文本（支持 § 颜色代码）
     * @param command 点击执行的命令
     * @param hoverText 悬停提示
     */
    public static void sendClickableButton(Player player, String message, String buttonText,
                                           String command, String hoverText) {
        if (message != null && !message.isEmpty()) {
            player.sendMessage(message);
        }

        TextComponent button = new TextComponent(buttonText);
        button.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command));
        button.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
            new ComponentBuilder(hoverText).create()));

        player.spigot().sendMessage(button);
    }
}
