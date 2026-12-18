package top.mcocet.orcak.util;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import top.mcocet.orcak.Orcak;

import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 隐身状态管理：隐身玩家仅对拥有查看权限的玩家可见
 */
public class VanishManager {

    private static final String SEE_PERMISSION = "orcak.vanish.see";

    private final Orcak plugin;
    private final Set<UUID> vanished = ConcurrentHashMap.newKeySet();

    public VanishManager(Orcak plugin) {
        this.plugin = plugin;
    }

    public boolean isVanished(Player player) {
        Boolean cmiState = CMIHook.isVanished(player);
        if (cmiState != null) {
            return cmiState;
        }
        return vanished.contains(player.getUniqueId());
    }

    /**
     * 切换隐身状态，返回切换后的状态（true 为已隐身）
     */
    public boolean toggle(Player player) {
        boolean current = isVanished(player);
        Boolean cmiResult = CMIHook.setVanished(player, !current);
        if (cmiResult != null) {
            return cmiResult;
        }

        boolean nowVanished;
        if (vanished.remove(player.getUniqueId())) {
            nowVanished = false;
        } else {
            vanished.add(player.getUniqueId());
            nowVanished = true;
        }
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.getUniqueId().equals(player.getUniqueId())) {
                continue;
            }
            boolean canSee = other.isOp() || other.hasPermission(SEE_PERMISSION);
            boolean hide = nowVanished && !canSee;
            TeleportUtil.runForPlayer(plugin, other, () -> {
                if (!other.isOnline() || !player.isOnline()) {
                    return;
                }
                if (hide) {
                    other.hidePlayer(plugin, player);
                } else {
                    other.showPlayer(plugin, player);
                }
            });
        }
        return nowVanished;
    }

    /**
     * 玩家加入服务器时，将当前所有隐身玩家对其隐藏（除非有查看权限）
     */
    public void onPlayerJoin(Player player) {
        if (CMIHook.isAvailable()) {
            return;
        }
        if (player.isOp() || player.hasPermission(SEE_PERMISSION)) {
            return;
        }
        for (UUID vanishedId : new ArrayList<>(vanished)) {
            Player vanishedPlayer = Bukkit.getPlayer(vanishedId);
            if (vanishedPlayer == null || vanishedPlayer.getUniqueId().equals(player.getUniqueId())) {
                continue;
            }
            TeleportUtil.runForPlayer(plugin, player, () -> {
                if (player.isOnline() && vanishedPlayer.isOnline()) {
                    player.hidePlayer(plugin, vanishedPlayer);
                }
            });
        }
    }

    public void onPlayerQuit(Player player) {
        vanished.remove(player.getUniqueId());
    }
}
