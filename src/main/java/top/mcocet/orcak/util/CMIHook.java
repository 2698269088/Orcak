package top.mcocet.orcak.util;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.Set;
import java.util.UUID;

/**
 * CMI 可选兼容层：仅在 CMI 已加载且 API 可用时启用，通过反射调用其公开方法，
 * 使隐身、禁言、背包/末影箱界面与 CMI 状态互通；调用失败时调用方回退到内置实现。
 */
public final class CMIHook {

    private static final String CMI_PLUGIN_NAME = "CMI";

    private static volatile boolean resolved;
    private static volatile boolean available;
    private static volatile boolean errorLogged;

    private static Method cmiGetInstance;
    private static Method getVanishManager;
    private static Method vanishGetVanishedOnlineList;
    private static Method vanishAddPlayer;
    private static Method vanishRemovePlayer;
    private static Method getPlayerManager;
    private static Method playerGetUserByUuid;
    private static Method userIsMuted;
    private static Method userSetMutedUntil;
    private static Method userSetMutedReason;
    private static Method userAddForDelayedSave;
    private static Method getRegChestManager;
    private static Method regChestOpenInventory;
    private static Method getEnderChestManager;
    private static Method enderChestOpen;

    private CMIHook() {
    }

    public static boolean isAvailable() {
        return ensureResolved();
    }

    private static boolean ensureResolved() {
        Plugin cmiPlugin = Bukkit.getPluginManager().getPlugin(CMI_PLUGIN_NAME);
        if (cmiPlugin == null || !cmiPlugin.isEnabled()) {
            return false;
        }
        if (resolved) {
            return available;
        }
        synchronized (CMIHook.class) {
            if (resolved) {
                return available;
            }
            try {
                ClassLoader loader = cmiPlugin.getClass().getClassLoader();
                Class<?> cmiClass = Class.forName("com.Zrips.CMI.CMI", false, loader);
                Class<?> vanishClass = Class.forName("com.Zrips.CMI.Modules.Vanish.VanishManager", false, loader);
                Class<?> playerManagerClass = Class.forName("com.Zrips.CMI.PlayerManager", false, loader);
                Class<?> userClass = Class.forName("com.Zrips.CMI.Containers.CMIUser", false, loader);
                Class<?> regChestClass = Class.forName("com.Zrips.CMI.Modules.InvRegEditor.RegChestManager", false, loader);
                Class<?> enderChestClass = Class.forName("com.Zrips.CMI.Modules.InvEndEditor.EnderChestManager", false, loader);

                cmiGetInstance = cmiClass.getMethod("getInstance");
                getVanishManager = cmiClass.getMethod("getVanishManager");
                vanishGetVanishedOnlineList = vanishClass.getMethod("getVanishedOnlineList");
                vanishAddPlayer = vanishClass.getMethod("addPlayer", Player.class);
                vanishRemovePlayer = vanishClass.getMethod("removePlayer", Player.class);
                getPlayerManager = cmiClass.getMethod("getPlayerManager");
                playerGetUserByUuid = playerManagerClass.getMethod("getUser", UUID.class);
                userIsMuted = userClass.getMethod("isMuted");
                userSetMutedUntil = userClass.getMethod("setMutedUntil", long.class);
                userSetMutedReason = userClass.getMethod("setMutedReason", String.class);
                userAddForDelayedSave = userClass.getMethod("addForDelayedSave");
                getRegChestManager = cmiClass.getMethod("getRegChestManager");
                regChestOpenInventory = regChestClass.getMethod("openInventory", Player.class, Player.class);
                getEnderChestManager = cmiClass.getMethod("getEnderChestManager");
                enderChestOpen = enderChestClass.getMethod("openEnderChest", Player.class, Player.class);

                resolved = true;
                available = true;
                Bukkit.getLogger().info("[Orcak] 已检测到 CMI，启用状态互通与界面委托");
                return true;
            } catch (Throwable t) {
                resolved = true;
                available = false;
                logErrorOnce("初始化 CMI 兼容层失败: " + t);
                return false;
            }
        }
    }

    private static void logErrorOnce(String message) {
        if (!errorLogged) {
            errorLogged = true;
            Bukkit.getLogger().warning("[Orcak] " + message + "，相关功能将回退到内置实现");
        }
    }

    // ==================== 隐身 ====================

    /**
     * @return CMI 中的隐身状态；CMI 不可用或读取失败时返回 null
     */
    public static Boolean isVanished(Player player) {
        if (!ensureResolved()) {
            return null;
        }
        try {
            Object cmi = cmiGetInstance.invoke(null);
            if (cmi == null) {
                return null;
            }
            Object vanishManager = getVanishManager.invoke(cmi);
            if (vanishManager == null) {
                return null;
            }
            Object result = vanishGetVanishedOnlineList.invoke(vanishManager);
            if (result instanceof Set) {
                return ((Set<?>) result).contains(player.getUniqueId());
            }
            return null;
        } catch (Throwable t) {
            logErrorOnce("读取 CMI 隐身状态失败: " + t);
            return null;
        }
    }

    /**
     * 通过 CMI 切换隐身状态
     * @return 切换后的状态；CMI 不可用或调用失败时返回 null
     */
    public static Boolean setVanished(Player player, boolean vanish) {
        if (!ensureResolved()) {
            return null;
        }
        try {
            Object cmi = cmiGetInstance.invoke(null);
            if (cmi == null) {
                return null;
            }
            Object vanishManager = getVanishManager.invoke(cmi);
            if (vanishManager == null) {
                return null;
            }
            if (vanish) {
                vanishAddPlayer.invoke(vanishManager, player);
            } else {
                vanishRemovePlayer.invoke(vanishManager, player);
            }
            Boolean state = isVanished(player);
            return state != null ? state : vanish;
        } catch (Throwable t) {
            logErrorOnce("切换 CMI 隐身状态失败: " + t);
            return null;
        }
    }

    // ==================== 禁言 ====================

    /**
     * @return CMI 中的禁言状态；CMI 不可用或读取失败时返回 null
     */
    public static Boolean isMuted(UUID playerId) {
        if (!ensureResolved()) {
            return null;
        }
        try {
            Object user = getUser(playerId);
            if (user == null) {
                return null;
            }
            Object result = userIsMuted.invoke(user);
            return result instanceof Boolean ? (Boolean) result : null;
        } catch (Throwable t) {
            logErrorOnce("读取 CMI 禁言状态失败: " + t);
            return null;
        }
    }

    /**
     * 同步禁言状态到 CMI（永久禁言 / 解除禁言）
     * @return 是否已成功同步；CMI 不可用或调用失败时返回 false
     */
    public static boolean setMuted(UUID playerId, boolean muted) {
        if (!ensureResolved()) {
            return false;
        }
        try {
            Object user = getUser(playerId);
            if (user == null) {
                return false;
            }
            userSetMutedUntil.invoke(user, muted ? Long.MAX_VALUE : 0L);
            userSetMutedReason.invoke(user, muted ? "Muted by administrator" : null);
            userAddForDelayedSave.invoke(user);
            return true;
        } catch (Throwable t) {
            logErrorOnce("同步 CMI 禁言状态失败: " + t);
            return false;
        }
    }

    private static Object getUser(UUID playerId) throws Exception {
        Object cmi = cmiGetInstance.invoke(null);
        if (cmi == null) {
            return null;
        }
        Object playerManager = getPlayerManager.invoke(cmi);
        if (playerManager == null) {
            return null;
        }
        return playerGetUserByUuid.invoke(playerManager, playerId);
    }

    // ==================== 背包 / 末影箱界面 ====================

    /**
     * 委托 CMI 打开并管理玩家背包界面
     * @return CMI 是否成功接管
     */
    public static boolean openPlayerInventory(Player viewer, Player target) {
        if (!ensureResolved()) {
            return false;
        }
        try {
            Object cmi = cmiGetInstance.invoke(null);
            if (cmi == null) {
                return false;
            }
            Object manager = getRegChestManager.invoke(cmi);
            if (manager == null) {
                return false;
            }
            Object result = regChestOpenInventory.invoke(manager, viewer, target);
            return result instanceof Boolean && (Boolean) result;
        } catch (Throwable t) {
            logErrorOnce("调用 CMI 背包界面失败: " + t);
            return false;
        }
    }

    /**
     * 委托 CMI 打开并管理其他玩家的末影箱界面
     * @return CMI 是否成功接管
     */
    public static boolean openEnderChest(Player viewer, Player target) {
        if (!ensureResolved()) {
            return false;
        }
        try {
            Object cmi = cmiGetInstance.invoke(null);
            if (cmi == null) {
                return false;
            }
            Object manager = getEnderChestManager.invoke(cmi);
            if (manager == null) {
                return false;
            }
            Object result = enderChestOpen.invoke(manager, viewer, target);
            return result instanceof Boolean && (Boolean) result;
        } catch (Throwable t) {
            logErrorOnce("调用 CMI 末影箱界面失败: " + t);
            return false;
        }
    }
}
