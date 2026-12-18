package top.mcocet.orcak.listener;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import top.mcocet.orcak.Orcak;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PositionLockListener implements Listener {

    private static final double MOVE_TOLERANCE_SQUARED = 0.01;
    private static final long MESSAGE_COOLDOWN_MILLIS = 2000L;

    private final Orcak plugin;
    private final Map<UUID, Long> lastMessageTime = new ConcurrentHashMap<>();

    public PositionLockListener(Orcak plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();

        if (!plugin.isPlayerPositionLocked(player)) {
            return;
        }

        Location lockedLocation = plugin.getLockedPosition(player);
        if (lockedLocation == null || lockedLocation.getWorld() == null) {
            // 世界不存在或锁已失效时不再阻塞玩家；Orcak 会记录警告并清除无效锁
            return;
        }

        Location to = event.getTo();
        if (to == null || to.getWorld() == null) {
            return;
        }

        if (to.getWorld().equals(lockedLocation.getWorld())
            && to.distanceSquared(lockedLocation) <= MOVE_TOLERANCE_SQUARED) {
            return;
        }

        // 跨世界无法通过事件改位置，使用传送；同世界直接修正移动目标
        if (!to.getWorld().equals(lockedLocation.getWorld())) {
            if (plugin.isFolia()) {
                player.teleportAsync(lockedLocation);
            } else {
                player.teleport(lockedLocation);
            }
        } else {
            Location target = lockedLocation.clone();
            target.setYaw(to.getYaw());
            target.setPitch(to.getPitch());
            event.setTo(target);
        }

        sendLockedMessage(player);
    }

    private void sendLockedMessage(Player player) {
        long now = System.currentTimeMillis();
        Long last = lastMessageTime.get(player.getUniqueId());
        if (last == null || now - last >= MESSAGE_COOLDOWN_MILLIS) {
            lastMessageTime.put(player.getUniqueId(), now);
            player.sendMessage("§c你的坐标已被锁定，无法移动！");
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        lastMessageTime.remove(event.getPlayer().getUniqueId());
    }
}
