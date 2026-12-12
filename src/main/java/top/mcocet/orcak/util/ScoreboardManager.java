package top.mcocet.orcak.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.megavex.scoreboardlibrary.api.ScoreboardLibrary;
import net.megavex.scoreboardlibrary.api.exception.NoPacketAdapterAvailableException;
import net.megavex.scoreboardlibrary.api.noop.NoopScoreboardLibrary;
import net.megavex.scoreboardlibrary.api.sidebar.Sidebar;
import net.megavex.scoreboardlibrary.api.sidebar.component.ComponentSidebarLayout;
import net.megavex.scoreboardlibrary.api.sidebar.component.SidebarComponent;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 玩家信息计分板管理器
 * 使用 scoreboard-library 为每个玩家显示个性化信息
 */
public class ScoreboardManager {

    private final JavaPlugin plugin;
    private ScoreboardLibrary scoreboardLibrary;

    // 每个玩家一个独立的 Sidebar
    private final Map<UUID, Sidebar> playerSidebars = new ConcurrentHashMap<>();

    // 更新任务
    private volatile Object updateTask;
    private final DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss");

    public ScoreboardManager(JavaPlugin plugin) {
        this.plugin = plugin;
        initScoreboardLibrary();
    }

    /**
     * 初始化计分板库
     */
    private void initScoreboardLibrary() {
        try {
            scoreboardLibrary = ScoreboardLibrary.loadScoreboardLibrary(plugin);
            plugin.getLogger().info("[Scoreboard] scoreboard-library 加载成功！");
        } catch (NoPacketAdapterAvailableException e) {
            scoreboardLibrary = new NoopScoreboardLibrary();
            plugin.getLogger().warning("[Scoreboard] 服务器版本不支持，计分板功能将不可见！");
        }
    }

    /**
     * 为玩家创建或获取侧边栏
     */
    private Sidebar getOrCreateSidebar(Player player) {
        UUID uuid = player.getUniqueId();
        Sidebar sidebar = playerSidebars.get(uuid);

        if (sidebar == null || sidebar.closed()) {
            sidebar = scoreboardLibrary.createSidebar();
            playerSidebars.put(uuid, sidebar);
            sidebar.addPlayer(player);
        }

        return sidebar;
    }

    /**
     * 为玩家启用计分板
     */
    public void enableForPlayer(Player player) {
        if (!isEnabled()) return;

        Sidebar sidebar = getOrCreateSidebar(player);
        sidebar.addPlayer(player);

        // 立即更新一次
        updatePlayerSidebar(player);
    }

    /**
     * 为玩家禁用计分板
     */
    public void disableForPlayer(Player player) {
        UUID uuid = player.getUniqueId();
        Sidebar sidebar = playerSidebars.remove(uuid);
        if (sidebar != null && !sidebar.closed()) {
            sidebar.removePlayer(player);
            sidebar.close();
        }
    }

    /**
     * 切换玩家计分板状态
     */
    public boolean togglePlayer(Player player) {
        if (playerSidebars.containsKey(player.getUniqueId())) {
            disableForPlayer(player);
            return false;
        } else {
            enableForPlayer(player);
            return true;
        }
    }

    /**
     * 检查玩家是否启用了计分板
     */
    public boolean isEnabledForPlayer(Player player) {
        return playerSidebars.containsKey(player.getUniqueId());
    }

    /**
     * 检查功能是否启用
     */
    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("scoreboard.enabled", true);
    }

    /**
     * 启动更新定时器
     */
    public void startUpdater() {
        if (!isEnabled()) return;

        FileConfiguration config = plugin.getConfig();
        long updateInterval = config.getLong("scoreboard.update-interval-ticks", 20L);

        // 为当前在线玩家启用计分板
        if (config.getBoolean("scoreboard.default-show", true)) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                runOnPlayer(player, () -> enableForPlayer(player));
            }
        }

        if (isFolia()) {
            // 全局任务只负责派发；玩家数据必须在其所属区域线程读取
            updateTask = Bukkit.getGlobalRegionScheduler().runAtFixedRate(
                plugin,
                (task) -> scheduleAllSidebarUpdates(),
                updateInterval,
                updateInterval
            );
        } else {
            updateTask = Bukkit.getScheduler().runTaskTimer(
                plugin,
                this::scheduleAllSidebarUpdates,
                updateInterval,
                updateInterval
            );
        }
    }

    /**
     * 更新所有玩家的计分板。
     */
    public void updateAllSidebars() {
        scheduleAllSidebarUpdates();
    }

    private void scheduleAllSidebarUpdates() {
        if (!isEnabled()) return;

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!playerSidebars.containsKey(player.getUniqueId())) {
                continue;
            }
            runOnPlayer(player, () -> {
                if (player.isOnline() && playerSidebars.containsKey(player.getUniqueId())) {
                    updatePlayerSidebar(player);
                }
            });
        }
    }

    private void runOnPlayer(Player player, Runnable action) {
        if (!isFolia()) {
            if (Bukkit.isPrimaryThread()) {
                action.run();
            } else {
                Bukkit.getScheduler().runTask(plugin, action);
            }
            return;
        }

        player.getScheduler().run(plugin, task -> action.run(), null);
    }

    /**
     * 更新特定玩家的计分板
     */
    public void updatePlayerSidebar(Player player) {
        if (!isEnabled()) return;

        Sidebar sidebar = getOrCreateSidebar(player);
        if (sidebar.closed()) return;

        FileConfiguration config = plugin.getConfig();
        String titleText = config.getString("scoreboard.title", "&6&l服务器信息");

        // 构建标题
        Component title = Component.text(stripColorCodes(titleText))
            .color(NamedTextColor.GOLD)
            .decorate(TextDecoration.BOLD);

        // 构建行内容
        SidebarComponent lines = buildLinesComponent(config, player);

        // 创建布局并应用
        ComponentSidebarLayout layout = new ComponentSidebarLayout(
            SidebarComponent.staticLine(title),
            lines
        );
        layout.apply(sidebar);
    }

    /**
     * 构建计分板行组件
     */
    private SidebarComponent buildLinesComponent(FileConfiguration config, Player player) {
        SidebarComponent.Builder builder = SidebarComponent.builder();

        List<String> lines = config.getStringList("scoreboard.lines");
        if (lines.isEmpty()) {
            lines = Arrays.asList(
                "player_name",
                "blank",
                "play_time",
                "kills",
                "deaths",
                "kd_ratio",
                "blank",
                "online_players",
                "world",
                "time",
                "blank",
                "server_tps"
            );
        }

        for (String line : lines) {
            String finalLine = line;
            builder.addDynamicLine(() -> getLineComponent(finalLine, player));
        }

        return builder.build();
    }

    /**
     * 获取特定行的组件 - 彩色版本
     */
    private Component getLineComponent(String lineType, Player player) {
        switch (lineType.toLowerCase()) {
            case "blank":
                return Component.empty();
            case "player_name":
                return formatLine("玩家", player.getName(), NamedTextColor.AQUA);
            case "play_time":
                return formatLine("游戏时间", getPlayTime(player), NamedTextColor.GOLD);
            case "kills":
                return formatLine("击杀数", String.valueOf(getKills(player)), NamedTextColor.GREEN);
            case "deaths":
                return formatLine("死亡数", String.valueOf(getDeaths(player)), NamedTextColor.RED);
            case "kd_ratio":
                String kd = getKDRatio(player);
                NamedTextColor kdColor = NamedTextColor.GREEN;
                try {
                    double kdValue = Double.parseDouble(kd);
                    if (kdValue < 1.0) kdColor = NamedTextColor.RED;
                    else if (kdValue < 2.0) kdColor = NamedTextColor.YELLOW;
                    else kdColor = NamedTextColor.GREEN;
                } catch (NumberFormatException ignored) {}
                return formatLine("K/D", kd, kdColor);
            case "online_players":
                return formatLine("在线", Bukkit.getOnlinePlayers().size() + "/" + Bukkit.getMaxPlayers(), NamedTextColor.AQUA);
            case "world":
                World world = player.getWorld();
                return formatLine("世界", world != null ? world.getName() : "未知", NamedTextColor.LIGHT_PURPLE);
            case "time":
                return formatLine("时间", timeFormat.format(LocalTime.now()), NamedTextColor.YELLOW);
            case "server_tps":
                double tps = getTPS();
                NamedTextColor tpsColor = tps >= 18.0 ? NamedTextColor.GREEN : (tps >= 15.0 ? NamedTextColor.YELLOW : NamedTextColor.RED);
                return formatLine("TPS", String.format("%.1f", tps), tpsColor);
            case "ping":
                int ping = player.getPing();
                NamedTextColor pingColor = ping < 100 ? NamedTextColor.GREEN : (ping < 200 ? NamedTextColor.YELLOW : NamedTextColor.RED);
                return formatLine("延迟", ping + "ms", pingColor);
            case "coordinates":
                return formatLine("坐标", String.format("%.0f, %.0f, %.0f", player.getX(), player.getY(), player.getZ()), NamedTextColor.BLUE);
            case "money":
                return formatLine("金币", "N/A", NamedTextColor.GOLD);
            default:
                return Component.text(stripColorCodes(lineType), NamedTextColor.WHITE);
        }
    }

    /**
     * 格式化行内容 - 彩色版本
     */
    private Component formatLine(String label, String value) {
        return Component.text()
            .append(Component.text("▸ ", NamedTextColor.YELLOW))
            .append(Component.text(label, NamedTextColor.GRAY))
            .append(Component.text(": ", NamedTextColor.DARK_GRAY))
            .append(Component.text(value, NamedTextColor.GREEN))
            .build();
    }

    /**
     * 格式化行内容 - 带自定义值颜色
     */
    private Component formatLine(String label, String value, NamedTextColor valueColor) {
        return Component.text()
            .append(Component.text("▸ ", NamedTextColor.YELLOW))
            .append(Component.text(label, NamedTextColor.GRAY))
            .append(Component.text(": ", NamedTextColor.DARK_GRAY))
            .append(Component.text(value, valueColor))
            .build();
    }

    /**
     * 获取玩家游戏时间
     */
    private String getPlayTime(Player player) {
        DatabaseManager dbManager = null;
        if (plugin instanceof top.mcocet.orcak.Orcak) {
            dbManager = ((top.mcocet.orcak.Orcak) plugin).getDatabaseManager();
        }

        if (dbManager == null) return "N/A";
        PlayerStats stats = dbManager.getPlayerStats(player.getUniqueId());
        if (stats == null) return "0分钟";

        long seconds = stats.getPlayTime();
        if (seconds < 60) return seconds + "秒";
        if (seconds < 3600) return (seconds / 60) + "分钟";
        if (seconds < 86400) return (seconds / 3600) + "小时" + ((seconds % 3600) / 60) + "分";
        return (seconds / 86400) + "天" + ((seconds % 86400) / 3600) + "小时";
    }

    /**
     * 获取玩家击杀数
     */
    private int getKills(Player player) {
        DatabaseManager dbManager = null;
        if (plugin instanceof top.mcocet.orcak.Orcak) {
            dbManager = ((top.mcocet.orcak.Orcak) plugin).getDatabaseManager();
        }

        if (dbManager == null) return 0;
        PlayerStats stats = dbManager.getPlayerStats(player.getUniqueId());
        return stats != null ? stats.getKills() : 0;
    }

    /**
     * 获取玩家死亡数
     */
    private int getDeaths(Player player) {
        DatabaseManager dbManager = null;
        if (plugin instanceof top.mcocet.orcak.Orcak) {
            dbManager = ((top.mcocet.orcak.Orcak) plugin).getDatabaseManager();
        }

        if (dbManager == null) return 0;
        PlayerStats stats = dbManager.getPlayerStats(player.getUniqueId());
        return stats != null ? stats.getDeaths() : 0;
    }

    /**
     * 获取玩家K/D比率
     */
    private String getKDRatio(Player player) {
        int kills = getKills(player);
        int deaths = getDeaths(player);
        if (deaths == 0) return kills > 0 ? String.valueOf(kills) : "0";
        return String.format("%.2f", (double) kills / deaths);
    }

    /**
     * 获取服务器TPS
     */
    private double getTPS() {
        try {
            return Bukkit.getServer().getTPS()[0];
        } catch (Exception e) {
            return 20.0;
        }
    }

    /**
     * 去除 & 颜色代码
     */
    private String stripColorCodes(String text) {
        if (text == null) return "";
        return text.replaceAll("&[0-9a-fk-or]", "");
    }

    /**
     * 检查是否 Folia 环境
     */
    private boolean isFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /**
     * 配置重载后重新应用开关和更新间隔。
     */
    public void reload() {
        if (updateTask != null) {
            if (updateTask instanceof org.bukkit.scheduler.BukkitTask) {
                ((org.bukkit.scheduler.BukkitTask) updateTask).cancel();
            } else if (updateTask instanceof io.papermc.paper.threadedregions.scheduler.ScheduledTask) {
                ((io.papermc.paper.threadedregions.scheduler.ScheduledTask) updateTask).cancel();
            }
            updateTask = null;
        }

        // 先完整撤下旧 Sidebar，再按新配置重建，避免旧行或旧开关残留
        for (Player player : new ArrayList<>(Bukkit.getOnlinePlayers())) {
            runOnPlayer(player, () -> disableForPlayer(player));
        }

        if (isEnabled()) {
            startUpdater();
        }
    }

    /**
     * 清理资源
     */
    public void cleanup() {
        if (updateTask != null) {
            if (updateTask instanceof org.bukkit.scheduler.BukkitTask) {
                ((org.bukkit.scheduler.BukkitTask) updateTask).cancel();
            } else if (updateTask instanceof io.papermc.paper.threadedregions.scheduler.ScheduledTask) {
                ((io.papermc.paper.threadedregions.scheduler.ScheduledTask) updateTask).cancel();
            }
        }

        // 关闭所有玩家的 sidebar
        for (Sidebar sidebar : playerSidebars.values()) {
            if (sidebar != null && !sidebar.closed()) {
                sidebar.close();
            }
        }
        playerSidebars.clear();

        if (scoreboardLibrary != null && !scoreboardLibrary.closed()) {
            scoreboardLibrary.close();
        }
    }
}
