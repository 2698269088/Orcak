package top.mcocet.orcak.command.OrcakCommand;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * /orcak ground <玩家> - 强制将玩家拉回地面并持续施加伤害
 */
public class GroundCommand implements SubCommand {

    private final CommandContext context;

    private final Map<UUID, Object> groundTasks = new ConcurrentHashMap<>();
    private final Map<UUID, Deque<Long>> groundPullTimestamps = new ConcurrentHashMap<>();
    private final Map<UUID, GroundLockSession> groundLockSessions = new ConcurrentHashMap<>();

    public GroundCommand(CommandContext context) {
        this.context = context;
    }

    @Override
    public String name() {
        return "ground";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin")) {
            context.sendNoPermission(sender);
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak ground <玩家>");
            return true;
        }

        String playerName = args[1];
        Player targetPlayer = Bukkit.getPlayer(playerName);
        if (targetPlayer == null || !targetPlayer.isOnline()) {
            sender.sendMessage("§c玩家 " + playerName + " 不在线。");
            return true;
        }

        UUID targetId = targetPlayer.getUniqueId();
        stopGroundTask(targetId);
        groundPullTimestamps.remove(targetId);
        releaseGroundLock(targetId, false);

        if (context.getPlugin().getFlyCommand() != null
            && context.getPlugin().getFlyCommand().stopFlightForGround(targetPlayer)) {
            targetPlayer.sendMessage("§e你的 /fly 飞行已被 Ground 处理结束。");
        }

        long interval = context.getPlugin().getConfigManager().getConfig().getLong("ground-command.check-interval-ticks", 5L);
        if (interval < 1L) {
            interval = 1L;
        }

        if (context.getPlugin().isFolia()) {
            ScheduledTask task = targetPlayer.getScheduler().runAtFixedRate(
                context.getPlugin(),
                (t) -> groundMonitorTick(sender, targetPlayer),
                null,
                1L,
                interval
            );
            groundTasks.put(targetPlayer.getUniqueId(), task);
        } else {
            BukkitTask task = Bukkit.getScheduler().runTaskTimer(
                context.getPlugin(),
                () -> groundMonitorTick(sender, targetPlayer),
                1L,
                interval
            );
            groundTasks.put(targetPlayer.getUniqueId(), task);
        }
        return true;
    }

    private void groundMonitorTick(CommandSender sender, Player targetPlayer) {
        UUID uuid = targetPlayer.getUniqueId();

        if (!targetPlayer.isOnline() || targetPlayer.isDead()) {
            stopGroundTask(uuid);
            groundPullTimestamps.remove(uuid);
            releaseGroundLock(uuid, false);
            return;
        }

        if (targetPlayer.isOnGround() || targetPlayer.isInWater() || targetPlayer.isInLava()) {
            stopGroundTask(uuid);
            groundPullTimestamps.remove(uuid);
            return;
        }

        boolean pulled = pullPlayerToGround(targetPlayer);
        if (!pulled) {
            context.runForSender(sender, () -> sender.sendMessage(
                "§c未找到地面，已停止对玩家 " + targetPlayer.getName() + " 的拉回。"));
            stopGroundTask(uuid);
            groundPullTimestamps.remove(uuid);
            return;
        }

        long now = System.currentTimeMillis();
        long windowMillis = (long) (context.getPlugin().getConfigManager().getConfig()
            .getDouble("ground-command.pull-window-seconds", 2.0) * 1000);
        Deque<Long> timestamps = groundPullTimestamps
            .computeIfAbsent(uuid, k -> new ConcurrentLinkedDeque<>());
        timestamps.addLast(now);
        while (!timestamps.isEmpty() && now - timestamps.peekFirst() > windowMillis) {
            timestamps.pollFirst();
        }

        applyGroundDamage(targetPlayer);

        int maxPulls = context.getPlugin().getConfigManager().getConfig()
            .getInt("ground-command.max-pulls", 6);
        if (timestamps.size() > maxPulls) {
            stopGroundTask(uuid);
            groundPullTimestamps.remove(uuid);

            boolean lockOnExceed = context.getPlugin().getConfigManager().getConfig()
                .getBoolean("ground-command.lock-on-exceed", false);
            if (lockOnExceed) {
                triggerGroundLock(sender, targetPlayer);
            } else {
                double windowSeconds = context.getPlugin().getConfigManager().getConfig()
                    .getDouble("ground-command.pull-window-seconds", 2.0);
                settleGroundHealth(targetPlayer);
                context.runForSender(sender, () -> sender.sendMessage("§e玩家 " + targetPlayer.getName() + " 在 " +
                    windowSeconds + " 秒内被拉回次数过多，已停止拉回。"));
                targetPlayer.sendMessage("§c你短时间内被拉回次数过多，拉回已停止！");
                context.getPlugin().getLogger().info("[Ground] " + targetPlayer.getName() +
                    " 拉回次数过多，已停止拉回（未启用位置锁定）");
            }
        }
    }

    private boolean pullPlayerToGround(Player targetPlayer) {
        Location currentLoc = targetPlayer.getLocation();
        org.bukkit.World world = currentLoc.getWorld();

        int foundY = -1;
        boolean isLiquid = false;
        for (int y = (int) currentLoc.getY(); y >= world.getMinHeight(); y--) {
            Block block = world.getBlockAt((int) currentLoc.getX(), y, (int) currentLoc.getZ());
            if (block.getType() != Material.AIR) {
                foundY = y;
                Material type = block.getType();
                isLiquid = type == Material.WATER || type == Material.LAVA;
                break;
            }
        }

        if (foundY == -1) {
            return false;
        }

        Location targetLoc = currentLoc.clone();
        targetLoc.setY(isLiquid ? foundY : foundY + 1);

        if (context.getPlugin().isFolia()) {
            targetPlayer.teleportAsync(targetLoc);
        } else {
            targetPlayer.teleport(targetLoc);
        }
        return true;
    }

    private void stopGroundTask(UUID uuid) {
        Object task = groundTasks.remove(uuid);
        context.cancelTask(task);
    }

    private void triggerGroundLock(CommandSender sender, Player targetPlayer) {
        double lockSeconds = context.getPlugin().getConfigManager().getConfig()
            .getDouble("ground-command.lock-seconds", 10.0);
        UUID targetId = targetPlayer.getUniqueId();
        releaseGroundLock(targetId, false);

        boolean ownsLock = !context.getPlugin().isPlayerPositionLocked(targetPlayer);
        if (ownsLock) {
            context.getPlugin().lockPlayerPosition(targetPlayer, targetPlayer.getLocation());
        }

        GroundLockSession session = new GroundLockSession(targetId, targetPlayer.getName(), ownsLock);
        groundLockSessions.put(targetId, session);

        double windowSeconds = context.getPlugin().getConfigManager().getConfig()
            .getDouble("ground-command.pull-window-seconds", 2.0);
        context.runForSender(sender, () -> sender.sendMessage("§e玩家 " + targetPlayer.getName() + " 在 " +
            windowSeconds + " 秒内被拉回次数过多，已锁定其位置 " + lockSeconds + " 秒。"));
        targetPlayer.sendMessage("§c你短时间内被拉回次数过多，位置已被锁定！");
        context.getPlugin().getLogger().info("[Ground] " + sender.getName() + " 通过 ground 命令处理了 " +
            targetPlayer.getName() + "，临时锁 " + lockSeconds + " 秒");

        long delayTicks = Math.max(1L, (long) (lockSeconds * 20));
        if (context.getPlugin().isFolia()) {
            session.task = targetPlayer.getScheduler().runDelayed(context.getPlugin(),
                (task) -> finishGroundLock(targetId), null, delayTicks);
        } else {
            session.task = Bukkit.getScheduler().runTaskLater(context.getPlugin(),
                () -> finishGroundLock(targetId), delayTicks);
        }
    }

    private void finishGroundLock(UUID targetId) {
        GroundLockSession session = groundLockSessions.remove(targetId);
        if (session == null) {
            return;
        }
        if (session.ownsLock) {
            try {
                context.getPlugin().unlockPlayerPosition(targetId, session.playerName);
            } catch (RuntimeException e) {
                context.getPlugin().getLogger().severe("[Ground] 解除临时位置锁失败: " + e.getMessage());
            }
        }

        Player targetPlayer = Bukkit.getPlayer(targetId);
        if (targetPlayer != null && targetPlayer.isOnline()) {
            settleGroundHealth(targetPlayer);
            targetPlayer.sendMessage(session.ownsLock ? "§e你的位置已解锁。"
                : "§eGround 临时处理已结束，原有位置锁保持不变。");
            context.getPlugin().getLogger().info("[Ground] " + targetPlayer.getName() + " 的 Ground 临时锁已结束");
        }
    }

    private void releaseGroundLock(UUID targetId, boolean settleHealth) {
        GroundLockSession session = groundLockSessions.remove(targetId);
        if (session == null) {
            return;
        }
        context.cancelTask(session.task);
        if (session.ownsLock) {
            try {
                context.getPlugin().unlockPlayerPosition(targetId, session.playerName);
            } catch (RuntimeException e) {
                context.getPlugin().getLogger().severe("[Ground] 清理临时位置锁失败: " + e.getMessage());
            }
        }

        if (settleHealth) {
            Player targetPlayer = Bukkit.getPlayer(targetId);
            if (targetPlayer != null && targetPlayer.isOnline()) {
                settleGroundHealth(targetPlayer);
            }
        }
    }

    private void settleGroundHealth(Player targetPlayer) {
        if (!targetPlayer.isOnline() || targetPlayer.isDead()) {
            return;
        }
        double keepHealth = context.getPlugin().getConfigManager().getConfig()
            .getDouble("ground-command.keep-health", 1.0);
        if (keepHealth < 0) {
            return;
        }

        double maxHealth = targetPlayer.getAttribute(Attribute.MAX_HEALTH).getValue();
        double targetHealth = Math.min(keepHealth, maxHealth);
        double currentHealth = targetPlayer.getHealth();
        if (currentHealth > targetHealth) {
            targetPlayer.damage(currentHealth - targetHealth);
        }
    }

    private void applyGroundDamage(Player targetPlayer) {
        double damage = context.getPlugin().getConfigManager().getConfig().getDouble("ground-command.damage", 10.0);
        if (damage <= 0) {
            return;
        }
        if (context.getPlugin().isFolia()) {
            targetPlayer.getScheduler().runDelayed(context.getPlugin(), (task) -> {
                if (targetPlayer.isOnline() && !targetPlayer.isDead()) {
                    targetPlayer.damage(damage);
                }
            }, null, 1L);
        } else {
            Bukkit.getScheduler().runTask(context.getPlugin(), () -> {
                if (targetPlayer.isOnline() && !targetPlayer.isDead()) {
                    targetPlayer.damage(damage);
                }
            });
        }
    }

    @Override
    public void onPlayerQuit(UUID playerId) {
        stopGroundTask(playerId);
        groundPullTimestamps.remove(playerId);
        releaseGroundLock(playerId, false);
    }

    @Override
    public void cleanup() {
        for (UUID targetId : new ArrayList<>(groundTasks.keySet())) {
            stopGroundTask(targetId);
        }
        for (UUID targetId : new ArrayList<>(groundLockSessions.keySet())) {
            releaseGroundLock(targetId, false);
        }
        groundPullTimestamps.clear();
    }

    @Override
    public List<String> tabComplete(CommandContext context, CommandSender sender, String[] args) {
        if (args.length == 2) {
            return context.onlinePlayerNames(args[1]);
        }
        return List.of();
    }

    private static class GroundLockSession {
        private final UUID playerId;
        private final String playerName;
        private final boolean ownsLock;
        private Object task;

        private GroundLockSession(UUID playerId, String playerName, boolean ownsLock) {
            this.playerId = playerId;
            this.playerName = playerName;
            this.ownsLock = ownsLock;
        }
    }
}
