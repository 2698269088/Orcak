package top.mcocet.orcak.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import top.mcocet.orcak.Orcak;
import top.mcocet.orcak.util.DatabaseManager;
import top.mcocet.orcak.util.PlayerStats;

/**
 * 聊天颜色监听器
 * 为玩家聊天消息应用自定义颜色
 */
public class ChatColorListener implements Listener {

    private final Orcak plugin;
    private final DatabaseManager databaseManager;

    public ChatColorListener(Orcak plugin, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
    }

    @EventHandler
    public void onPlayerChat(AsyncChatEvent event) {
        // 检查聊天颜色功能是否启用
        boolean enabled = plugin.getConfigManager().getConfig()
            .getBoolean("chat-colors.enabled", true);
        if (!enabled) {
            return;
        }

        Player player = event.getPlayer();
        PlayerStats stats = databaseManager.getPlayerStats(player.getUniqueId());

        if (stats != null) {
            // 获取配置中的默认颜色
            String defaultNameColor = plugin.getConfigManager().getConfig()
                .getString("chat-colors.default-name-color", "&f");
            String defaultMessageColor = plugin.getConfigManager().getConfig()
                .getString("chat-colors.default-message-color", "&7");

            // 使用玩家自定义颜色或默认颜色
            String nameColor = stats.getNameColor() != null ? stats.getNameColor() : defaultNameColor;
            String messageColor = stats.getMessageColor() != null ? stats.getMessageColor() : defaultMessageColor;

            // 构建聊天格式（%1$s 为玩家名，%2$s 为消息内容占位符）
            StringBuilder formatBuilder = new StringBuilder();

            // 检查称号系统是否启用，并添加称号
            boolean titleEnabled = plugin.getConfigManager().getConfig()
                .getBoolean("title-system.enabled", true);
            if (titleEnabled) {
                String title = stats.getTitle();
                if (title != null && !title.isEmpty()) {
                    String titleFormat = plugin.getConfigManager().getConfig()
                        .getString("chat-colors.title-format", "&a[&b{title}&a]&r ");
                    String formattedTitle = titleFormat.replace("{title}", translateColorCodes(title));
                    formatBuilder.append(translateColorCodes(formattedTitle));
                }
            }

            // 名字格式
            String nameFormat = plugin.getConfigManager().getConfig()
                .getString("chat-colors.name-format", "&c<{name}&c>&r ");
            String formattedName = nameFormat.replace("{name}", nameColor + "%1$s");
            formatBuilder.append(translateColorCodes(formattedName));

            // 消息格式
            String msgFormat = plugin.getConfigManager().getConfig()
                .getString("chat-colors.message-format", "{message}%2$s");
            String formattedMsg = msgFormat.replace("{message}", messageColor);
            formatBuilder.append(formattedMsg);

            // 按 %2$s 拆分模板，消息内容直接使用组件拼接，避免玩家输入被当作颜色代码解析
            String template = formatBuilder.toString();
            String[] parts = template.split("%2\\$s", -1);
            String prefix = parts[0].replace("%1$s", player.getName());

            Component rendered = LegacyComponentSerializer.legacySection()
                .deserialize(translateColorCodes(prefix))
                .append(event.message());
            if (parts.length > 1 && !parts[1].isEmpty()) {
                String suffix = parts[1].replace("%1$s", player.getName());
                rendered = rendered.append(LegacyComponentSerializer.legacySection()
                    .deserialize(translateColorCodes(suffix)));
            }

            final Component finalRendered = rendered;
            event.renderer((source, sourceDisplayName, message, viewer) -> finalRendered);
        }
    }

    /**
     * 转换颜色代码 (& -> §)
     */
    private String translateColorCodes(String text) {
        if (text == null) return "";
        return text.replace('&', '§');
    }
}
