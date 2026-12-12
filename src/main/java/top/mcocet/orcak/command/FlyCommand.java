package top.mcocet.orcak.command;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import top.mcocet.orcak.Orcak;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 飞行命令
 * /fly - 开启或关闭飞行
 */
public class FlyCommand implements CommandExecutor, Listener {

    private final Orcak plugin;
    private final Map<UUID, FlightSession> activeFlights = new ConcurrentHashMap<>();

    public FlyCommand(Orcak plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!isEnabled()) {
            sender.sendMessage("§c服务器未开放飞行命令。");
            return true;
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return true;
        }

        Player player = (Player) sender;
        if (args.length > 0) {
            player.sendMessage("§c用法: /fly");
            return true;
        }

        if (hasNativeFlight(player.getGameMode())) {
            player.sendMessage("§e当前游戏模式已可飞行，无需使用 /fly。");
            return true;
        }

        UUID playerId = player.getUniqueId();
        if (activeFlights.containsKey(playerId)) {
            stopFlight(player, "§e飞行已关闭。");
        } else if (player.getAllowFlight() || player.isFlying()) {
            player.sendMessage("§e当前飞行能力由其他插件提供，Orcak 不会接管或关闭它。");
        } else {
            startFlight(player);
        }

        return true;
    }

    private void startFlight(Player player) {
        FlightSession session = new FlightSession(player);
        activeFlights.put(player.getUniqueId(), session);

        player.setAllowFlight(true);
        player.setFlying(true);
        player.sendMessage("§a飞行已开启，再次使用 /fly 可关闭。");

        int durationSeconds = Math.max(0, plugin.getConfigManager().getConfig()
            .getInt("fly-command.duration-seconds", 0));
        if (durationSeconds > 0) {
            scheduleExpiration(session, durationSeconds);
            player.sendMessage("§7本次飞行时长为 " + durationSeconds + " 秒。");
        } else {
            player.sendMessage("§7本次飞行不限时。");
        }
    }

    private void scheduleExpiration(FlightSession session, int durationSeconds) {
        Player player = session.player;
        long delayTicks = durationSeconds * 20L;

        if (plugin.isFolia()) {
            session.task = player.getScheduler().runDelayed(
                plugin,
                task -> expireFlight(session),
                null,
                delayTicks
            );
        } else {
            session.task = Bukkit.getScheduler().runTaskLater(
                plugin,
                () -> expireFlight(session),
                delayTicks
            );
        }
    }

    private void expireFlight(FlightSession session) {
        Player player = session.player;
        if (!activeFlights.remove(player.getUniqueId(), session)) {
            return;
        }

        session.task = null;
        disableFlight(player, player.getGameMode());
        if (player.isOnline()) {
            player.sendMessage("§e本次飞行时间已结束，飞行已关闭。");
        }
    }

    /**
     * 仅供 Ground 等内部功能结束 Orcak 自己创建的飞行会话，不影响外部飞行能力。
     */
    public boolean stopFlightForGround(Player player) {
        return stopFlight(player, null);
    }

    private boolean stopFlight(Player player, String message) {
        FlightSession session = activeFlights.remove(player.getUniqueId());
        if (session == null) {
            return false;
        }

        cancelTask(session.task);
        disableFlight(player, player.getGameMode());
        if (message != null && player.isOnline()) {
            player.sendMessage(message);
        }
        return true;
    }

    private void disableFlight(Player player, GameMode gameMode) {
        if (hasNativeFlight(gameMode)) {
            return;
        }

        player.setFlying(false);
        player.setAllowFlight(false);
    }

    private void cancelTask(Object task) {
        if (task instanceof org.bukkit.scheduler.BukkitTask) {
            ((org.bukkit.scheduler.BukkitTask) task).cancel();
        } else if (task instanceof io.papermc.paper.threadedregions.scheduler.ScheduledTask) {
            ((io.papermc.paper.threadedregions.scheduler.ScheduledTask) task).cancel();
        }
    }

    private boolean isEnabled() {
        return plugin.getConfigManager().getConfig().getBoolean("fly-command.enabled", false);
    }

    private boolean hasNativeFlight(GameMode gameMode) {
        return gameMode == GameMode.CREATIVE || gameMode == GameMode.SPECTATOR;
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        stopFlight(event.getPlayer(), null);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        Player player = event.getPlayer();
        FlightSession session = activeFlights.remove(player.getUniqueId());
        if (session == null) {
            return;
        }

        cancelTask(session.task);
        disableFlight(player, event.getNewGameMode());
    }

    /**
     * 配置重载后，如果功能被关闭，立即结束所有由本命令开启的飞行。
     */
    public void onConfigReload() {
        if (isEnabled()) {
            return;
        }

        for (FlightSession session : new ArrayList<>(activeFlights.values())) {
            Player player = session.player;
            runOnPlayer(player, () -> {
                if (activeFlights.remove(player.getUniqueId(), session)) {
                    cancelTask(session.task);
                    disableFlight(player, player.getGameMode());
                    if (player.isOnline()) {
                        player.sendMessage("§c飞行功能已关闭，本次飞行已结束。");
                    }
                }
            });
        }
    }

    private void runOnPlayer(Player player, Runnable action) {
        if (!plugin.isFolia()) {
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
     * 插件禁用时清理飞行状态和定时任务。
     */
    public void cleanup() {
        for (FlightSession session : new ArrayList<>(activeFlights.values())) {
            if (!activeFlights.remove(session.player.getUniqueId(), session)) {
                continue;
            }
            cancelTask(session.task);
            try {
                disableFlight(session.player, session.player.getGameMode());
            } catch (RuntimeException e) {
                plugin.getLogger().warning("[Fly] 插件禁用时清理飞行状态失败: " + e.getMessage());
            }
        }
        activeFlights.clear();
    }

    private static class FlightSession {
        private final Player player;
        private Object task;

        private FlightSession(Player player) {
            this.player = player;
        }
    }
}
