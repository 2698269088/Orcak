package top.mcocet.orcak.command;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.stream.Collectors;

// Folia 兼容导入
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import top.mcocet.orcak.util.DatabaseManager;
import top.mcocet.orcak.database.Database;
import top.mcocet.orcak.database.DatabaseFactory;
import top.mcocet.orcak.database.PlayerStatsData;
import top.mcocet.orcak.listener.GameModeLockListener;
import top.mcocet.orcak.Orcak;
import top.mcocet.orcak.util.PlayerStats;
import top.mcocet.orcak.util.TempBanManager;


/**
 * Orcak 母命令执行器
 * 处理 /orcak sync, /orcak set 等子命令
 */
public class OrcakCommand implements CommandExecutor, TabCompleter {
    
    private final Orcak plugin;
    private final DatabaseManager databaseManager;
    private final TempBanManager tempBanManager;


    // 存储跟随任务：key=管理员UUID, value=任务对象（BukkitTask 或 Folia ScheduledTask）
    private final Map<UUID, Object> followTasks = new ConcurrentHashMap<>();

    // 存储地面拉回监控任务：key=目标玩家UUID, value=任务对象（BukkitTask 或 Folia ScheduledTask）
    private final Map<UUID, Object> groundTasks = new ConcurrentHashMap<>();

    // 记录每个玩家每次拉回的时间戳（毫秒），用于统计时间窗口内的拉回次数：key=目标玩家UUID
    private final Map<UUID, java.util.Deque<Long>> groundPullTimestamps = new ConcurrentHashMap<>();

    // Ground 临时位置锁会话
    private final Map<UUID, GroundLockSession> groundLockSessions = new ConcurrentHashMap<>();
    
    // 保存插件实例引用（用于静态方法访问）
    private static Orcak pluginInstance;

    public OrcakCommand(Orcak plugin, DatabaseManager databaseManager, TempBanManager tempBanManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
        this.tempBanManager = tempBanManager;
        pluginInstance = plugin;  // 保存静态引用
    }
    
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // 全局权限检查：所有 /orcak 命令都需要管理员权限
        if (!sender.hasPermission("orcak.admin")) {
            sender.sendMessage("§c你没有权限使用此命令。");
            return true;
        }
        
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }
        
        String subCommand = args[0].toLowerCase();
        
        switch (subCommand) {
            case "sync":
                handleSync(sender, args);
                break;
            case "set":
                handleSet(sender, args);
                break;
            case "color":
                handleColor(sender, args);
                break;
            case "mute":
                handleMute(sender, args);
                break;
            case "unmute":
                handleUnmute(sender, args);
                break;
            case "muteall":
                handleMuteAll(sender, args);
                break;
            case "say":
                handleSay(sender, args);
                break;
            case "follow":
                handleFollow(sender, args);
                break;
            case "gamemode":
                handleGameModeLock(sender, args);
                break;
            case "reload":
                handleReload(sender, args);
                break;
            case "list":
                handleList(sender, args);
                break;
            case "listall":
                handleListAll(sender, args);
                break;
            case "info":
                handleInfo(sender, args);
                break;
            case "crash":
                handleCrash(sender, args);
                break;
            case "lockpos":
                handleLockPos(sender, args);
                break;
            case "unlockpos":
                handleUnlockPos(sender, args);
                break;
            case "addbanned":
                handleAddBannedItem(sender, args);
                break;
            case "removebanned":
                handleRemoveBannedItem(sender, args);
                break;
            case "listbanned":
                handleListBannedItems(sender, args);
                break;
            case "fill":
                handleFill(sender, args);
                break;
            case "migrate":
                handleMigrate(sender, args);
                break;
            case "delete":
                handleDelete(sender, args);
                break;
            case "gui":
                handleGui(sender, args);
                break;
            case "title":
                handleTitle(sender, args);
                break;
            case "unban":
                handleUnban(sender, args);
                break;
            case "adjustban":
                handleAdjustBan(sender, args);
                break;
            case "ground":
                handleGround(sender, args);
                break;
            case "help":
            default:
                sendHelp(sender);
                break;
        }
        
        return true;
    }
    
    private void handleSync(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.sync")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }
        
        if (args.length < 2) {
            // 同步所有玩家
            sender.sendMessage("§e正在同步所有玩家的原版数据，这可能需要一些时间...");
            int count = databaseManager.syncAllFromVanilla();
            sender.sendMessage("§a同步完成！共成功同步 " + count + " 名玩家的数据。");
            return;
        }
        
        // 同步指定玩家
        String playerName = args[1];
        OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerName);
        
        if (!offlinePlayer.hasPlayedBefore()) {
            sender.sendMessage("§c未找到玩家：" + playerName);
            return;
        }
        
        sender.sendMessage("§e正在同步 " + playerName + " 的原版数据...");
        int result = databaseManager.syncFromVanilla(offlinePlayer.getUniqueId(), playerName);
        
        if (result == 1) {
            sender.sendMessage("§a成功同步 " + playerName + " 的数据！");
        } else if (result == -1) {
            sender.sendMessage("§c该玩家没有原版统计数据文件。");
        } else {
            sender.sendMessage("§c同步过程中发生错误，请查看控制台日志。");
        }
    }
    
    private void handleSet(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.set")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }
        
        if (args.length < 4) {
            sender.sendMessage("§c用法: /orcak set <玩家名> <字段> <值>");
            sender.sendMessage("§7字段可选: playtime, kills, deaths");
            return;
        }
        
        String playerName = args[1];
        String field = args[2];
        
        long value;
        try {
            value = Long.parseLong(args[3]);
        } catch (NumberFormatException e) {
            sender.sendMessage("§c数值格式不正确。");
            return;
        }
        
        OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerName);
        if (!offlinePlayer.hasPlayedBefore()) {
            sender.sendMessage("§c未找到玩家：" + playerName);
            return;
        }
        
        boolean success = databaseManager.updatePlayerStat(offlinePlayer.getUniqueId(), playerName, field, value);
        
        if (success) {
            sender.sendMessage("§a已成功修改 " + playerName + " 的 " + field + " 为 " + value);
        } else {
            sender.sendMessage("§c未知的字段：" + field);
        }
    }
    
    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§6========== §eOrcak 管理命令 §6==========");
        sender.sendMessage("§7/orcak sync [玩家] - 同步原版数据（不填则同步全部）");
        sender.sendMessage("§7/orcak set <玩家> <字段> <值> - 手动修改数据");
        sender.sendMessage("§7  字段: playtime, kills, deaths");
        sender.sendMessage("§7/orcak color <名字颜色> [消息颜色] - 设置聊天颜色");
        sender.sendMessage("§7  颜色代码: &0-&9, &a-&f (例如: &c红色, &a绿色)");
        sender.sendMessage("§7/orcak mute <玩家> - 禁言玩家");
        sender.sendMessage("§7/orcak unmute <玩家> - 取消禁言玩家");
        sender.sendMessage("§7/orcak muteall - 开启/关闭全员禁言（临时性，重启失效）");
        sender.sendMessage("§7/orcak say <玩家> <消息> - 以指定玩家名义发送消息");
        sender.sendMessage("§7/orcak follow <玩家> - 跟随玩家（在头顶3格）");
        sender.sendMessage("§7/orcak gamemode <lock|unlock> <玩家> [模式] - 锁定/解锁游戏模式");
        sender.sendMessage("§7模式: survival, creative, adventure, spectator");
        sender.sendMessage("§7/orcak list - 列出有IP记录的玩家");
        sender.sendMessage("§7/orcak listall - 列出所有玩家（包含统计记录）");
        sender.sendMessage("§7/orcak info <玩家> - 查询指定玩家的全部信息");
        sender.sendMessage("§7/orcak lockpos <玩家> [x] [y] [z] [世界] - 锁定玩家坐标，无法移动");
        sender.sendMessage("§7  不指定坐标时锁定玩家当前坐标，指定坐标时锁定到指定坐标");
        sender.sendMessage("§7/orcak unlockpos <玩家> - 解除玩家坐标锁定");
        sender.sendMessage("§7/orcak addbanned - 将手中物品添加到违禁物品列表");
        sender.sendMessage("§7/orcak removebanned <索引> - 移除指定位置的违禁物品");
        sender.sendMessage("§7/orcak listbanned - 列出所有违禁物品");
        sender.sendMessage("§7/orcak fill <x1> <y1> <z1> <x2> <y2> <z2> <方块> [模式] [替换方块] - 无限制填充区域");
        sender.sendMessage("§7/orcak crash <玩家> [模式] - 对恶意玩家执行客户端崩溃反击");
        sender.sendMessage("§7/orcak unban <玩家> - 解封被投票封禁的玩家");
        sender.sendMessage("§7/orcak adjustban <玩家> <分钟> - 调整封禁时间（0=解封）");
        sender.sendMessage("§7/orcak title [玩家] - 打开称号设置界面（管理员可为他人设置）");
        sender.sendMessage("§7/orcak delete <玩家> - 从数据库中删除玩家数据");
        sender.sendMessage("§7/orcak migrate <sqlite|mysql> - 数据库迁移（SQLite与MySQL互迁）");
        sender.sendMessage("§7/orcak ground <玩家> - 强制拉回地面并持续施加伤害，频繁拉回将停止拉回并只保留指定血量（可配置改为锁定位置）");
        sender.sendMessage("§7/orcak reload - 重载配置文件");
        sender.sendMessage("§6================================");
    }
    
    private void handleColor(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return;
        }
        
        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak color <名字颜色> [消息颜色]");
            sender.sendMessage("§7示例: /orcak color &c &a (红色名字，绿色消息)");
            sender.sendMessage("§7可用颜色: &0黑, &1深蓝, &2深绿, &3深青, &4深红, &5深紫,");
            sender.sendMessage("§7          &6金黄, &7灰, &8深灰, &9蓝, &a绿, &b青,");
            sender.sendMessage("§7          &c红, &d粉, &e黄, &f白");
            return;
        }
        
        Player player = (Player) sender;
        String nameColor = args[1];
        String messageColor = args.length >= 3 ? args[2] : null;
        
        // 验证颜色代码格式
        if (!isValidColorCode(nameColor)) {
            sender.sendMessage("§c无效的名字颜色代码: " + nameColor);
            return;
        }
        
        if (messageColor != null && !isValidColorCode(messageColor)) {
            sender.sendMessage("§c无效的消息颜色代码: " + messageColor);
            return;
        }
        
        // 设置颜色
        boolean success = databaseManager.setPlayerChatColor(
            player.getUniqueId(), 
            player.getName(), 
            nameColor, 
            messageColor
        );
        
        if (success) {
            sender.sendMessage("§a聊天颜色设置成功！");
            sender.sendMessage("§7名字颜色: " + translateColorCodes(nameColor) + player.getName());
            if (messageColor != null) {
                sender.sendMessage("§7消息颜色: " + translateColorCodes(messageColor) + "这是一条测试消息");
            }
        } else {
            sender.sendMessage("§c设置失败，请重试。");
        }
    }
    
    /**
     * 验证颜色代码是否有效
     */
    private boolean isValidColorCode(String code) {
        if (code == null || code.length() != 2) {
            return false;
        }
        return code.charAt(0) == '&' && "0123456789aAbBcCdDeEfF".indexOf(code.charAt(1)) != -1;
    }
    
    /**
     * 转换颜色代码
     */
    private String translateColorCodes(String text) {
        if (text == null) return "";
        return text.replace('&', '§');
    }
    
    /**
     * 处理禁言命令
     */
    private void handleMute(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.mute")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }
        
        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak mute <玩家>");
            return;
        }
        
        String playerName = args[1];
        OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerName);
        
        if (!offlinePlayer.hasPlayedBefore()) {
            sender.sendMessage("§c未找到玩家：" + playerName);
            return;
        }
        
        boolean success = databaseManager.mutePlayer(offlinePlayer.getUniqueId(), playerName);
        
        if (success) {
            sender.sendMessage("§a已成功禁言玩家: " + playerName);
            
            // 如果玩家在线，通知他们
            Player onlinePlayer = offlinePlayer.getPlayer();
            if (onlinePlayer != null && onlinePlayer.isOnline()) {
                onlinePlayer.sendMessage("§c你已被管理员禁言，无法发送聊天消息！");
            }
        } else {
            sender.sendMessage("§c禁言失败，请重试。");
        }
    }
    
    /**
     * 处理取消禁言命令
     */
    private void handleUnmute(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.mute")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }
        
        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak unmute <玩家>");
            return;
        }
        
        String playerName = args[1];
        OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerName);
        
        if (!offlinePlayer.hasPlayedBefore()) {
            sender.sendMessage("§c未找到玩家：" + playerName);
            return;
        }
        
        boolean success = databaseManager.unmutePlayer(offlinePlayer.getUniqueId(), playerName);
        
        if (success) {
            sender.sendMessage("§a已成功取消禁言玩家: " + playerName);
            
            // 如果玩家在线，通知他们
            Player onlinePlayer = offlinePlayer.getPlayer();
            if (onlinePlayer != null && onlinePlayer.isOnline()) {
                onlinePlayer.sendMessage("§a你已被管理员解除禁言，现在可以发送聊天消息了！");
            }
        } else {
            sender.sendMessage("§c取消禁言失败，请重试。");
        }
    }
    
    /**
     * 处理全员禁言命令
     */
    private void handleMuteAll(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.mute")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }
        
        boolean currentState = plugin.isGlobalMuted();
        plugin.setGlobalMuted(!currentState);
        
        if (plugin.isGlobalMuted()) {
            sender.sendMessage("§a已开启全员禁言。所有非管理员玩家将无法发送聊天消息。");
            Bukkit.broadcastMessage("§c服务器已开启全员禁言！");
        } else {
            sender.sendMessage("§a已关闭全员禁言。玩家可以正常发送聊天消息。");
            Bukkit.broadcastMessage("§a服务器已关闭全员禁言。");
        }
        
        plugin.getLogger().info("[MuteAll] " + sender.getName() + (plugin.isGlobalMuted() ? " 开启了全员禁言" : " 关闭了全员禁言"));
    }
    
    /**
     * 处理代发消息命令
     */
    private void handleSay(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.say")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }
        
        if (args.length < 3) {
            sender.sendMessage("§c用法: /orcak say <玩家> <消息>");
            return;
        }
        
        String playerName = args[1];
        OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerName);
        
        if (!offlinePlayer.hasPlayedBefore()) {
            sender.sendMessage("§c未找到玩家：" + playerName);
            return;
        }
        
        // 构建消息内容（从第三个参数开始）
        StringBuilder messageBuilder = new StringBuilder();
        for (int i = 2; i < args.length; i++) {
            if (i > 2) {
                messageBuilder.append(" ");
            }
            messageBuilder.append(args[i]);
        }
        String message = messageBuilder.toString();
        
        // 获取玩家的聊天颜色设置
        PlayerStats stats = databaseManager.getPlayerStats(offlinePlayer.getUniqueId());
        String nameColor = stats != null ? stats.getNameColor() : "&f";
        String messageColor = stats != null ? stats.getMessageColor() : "&7";
        
        // 格式化消息（与ChatColorListener保持一致：<名字颜色>玩家名§r>消息颜色 消息）
        String formattedMessage = "<" + translateColorCodes(nameColor) + playerName + "§r>" + 
                                  translateColorCodes(messageColor) + " " + message;
        
        // 广播消息
        Bukkit.broadcastMessage(formattedMessage);
        
        // 记录日志
        plugin.getLogger().info("[SAY] " + sender.getName() + " 以 " + playerName + " 的名义发送: " + message);
        // sender.sendMessage("§a已以 " + playerName + " 的名义发送消息: " + message);
    }
    
    /**
     * 处理游戏模式锁定命令
     */
    private void handleGameModeLock(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.gamemode")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }
        
        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak gamemode <lock|unlock> <玩家> [模式]");
            sender.sendMessage("§7示例: /orcak gamemode lock Steve survival");
            sender.sendMessage("§7示例: /orcak gamemode unlock Steve");
            return;
        }
        
        String action = args[1].toLowerCase();
        
        if (action.equals("lock")) {
            // 锁定游戏模式
            if (args.length < 4) {
                sender.sendMessage("§c用法: /orcak gamemode lock <玩家> <模式>");
                sender.sendMessage("§7可用模式: survival, creative, adventure, spectator");
                return;
            }
            
            String playerName = args[2];
            Player targetPlayer = Bukkit.getPlayer(playerName);
            
            if (targetPlayer == null || !targetPlayer.isOnline()) {
                sender.sendMessage("§c玩家 " + playerName + " 不在线。");
                return;
            }
            
            String modeStr = args[3].toLowerCase();
            GameMode gameMode = parseGameMode(modeStr);
            
            if (gameMode == null) {
                sender.sendMessage("§c无效的游戏模式: " + modeStr);
                sender.sendMessage("§7可用模式: survival, creative, adventure, spectator");
                return;
            }
            
            // 锁定玩家的游戏模式
            GameModeLockListener.lockPlayer(targetPlayer, gameMode);
            
            // 立即将玩家设置为锁定的游戏模式
            targetPlayer.setGameMode(gameMode);
            
            sender.sendMessage("§a已锁定玩家 " + targetPlayer.getName() + " 的游戏模式为: " + getGameModeName(gameMode));
            targetPlayer.sendMessage("§e管理员已锁定你的游戏模式为: " + getGameModeName(gameMode));
            targetPlayer.sendMessage("§7你将无法修改游戏模式，直到管理员解锁。");
            
            plugin.getLogger().info("[GameModeLock] " + sender.getName() + " 锁定了 " + targetPlayer.getName() + " 的游戏模式为: " + getGameModeName(gameMode));
            
        } else if (action.equals("unlock")) {
            // 解锁游戏模式
            if (args.length < 3) {
                sender.sendMessage("§c用法: /orcak gamemode unlock <玩家>");
                return;
            }
            
            String playerName = args[2];
            Player targetPlayer = Bukkit.getPlayer(playerName);
            
            if (targetPlayer == null || !targetPlayer.isOnline()) {
                sender.sendMessage("§c玩家 " + playerName + " 不在线。");
                return;
            }
            
            // 检查是否被锁定
            if (!GameModeLockListener.isLocked(targetPlayer)) {
                sender.sendMessage("§c玩家 " + playerName + " 的游戏模式未被锁定。");
                return;
            }
            
            // 解锁玩家
            GameMode lockedMode = GameModeLockListener.getLockedMode(targetPlayer);
            GameModeLockListener.unlockPlayer(targetPlayer);
            
            sender.sendMessage("§a已解锁玩家 " + targetPlayer.getName() + " 的游戏模式（之前锁定为: " + getGameModeName(lockedMode) + "）");
            targetPlayer.sendMessage("§a管理员已解锁你的游戏模式，现在可以自由切换了。");
            
            plugin.getLogger().info("[GameModeLock] " + sender.getName() + " 解锁了 " + targetPlayer.getName() + " 的游戏模式");
            
        } else {
            sender.sendMessage("§c未知操作: " + action);
            sender.sendMessage("§7请使用 lock 或 unlock");
        }
    }
    
    /**
     * 解析游戏模式字符串
     */
    private GameMode parseGameMode(String modeStr) {
        switch (modeStr) {
            case "survival":
            case "s":
            case "0":
                return GameMode.SURVIVAL;
            case "creative":
            case "c":
            case "1":
                return GameMode.CREATIVE;
            case "adventure":
            case "a":
            case "2":
                return GameMode.ADVENTURE;
            case "spectator":
            case "sp":
            case "3":
                return GameMode.SPECTATOR;
            default:
                return null;
        }
    }
    
    /**
     * 获取游戏模式的中文名称
     */
    private String getGameModeName(GameMode mode) {
        switch (mode) {
            case SURVIVAL:
                return "生存模式";
            case CREATIVE:
                return "创造模式";
            case ADVENTURE:
                return "冒险模式";
            case SPECTATOR:
                return "旁观模式";
            default:
                return mode.toString();
        }
    }
    private void handleReload(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.reload")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }

        sender.sendMessage("§e正在重载配置文件...");

        try {
            // 同步刷新 plugin.getConfig()、ConfigManager 及构造时缓存的组件配置
            plugin.reloadPluginConfiguration();

            sender.sendMessage("§a配置文件重载成功！");
            sender.sendMessage("§7- 所有限制、消息、命令缓存和计分板配置已更新");
            sender.sendMessage("§7- 数据库类型等启动结构配置仍需重启服务器后生效");

            // 记录日志
            plugin.getLogger().info("配置文件已由 " + sender.getName() + " 重载");

        } catch (Exception e) {
            sender.sendMessage("§c配置文件重载失败: " + e.getMessage());
            plugin.getLogger().severe("配置文件重载失败: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * 处理 list 命令：列出数据库中所有玩家
     */
    private void handleList(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }

        java.util.List<java.util.Map<String, Object>> players = databaseManager.getAllPlayers();

        if (players.isEmpty()) {
            sender.sendMessage("§e数据库中暂无玩家记录。");
            return;
        }

        sender.sendMessage("§6========== §e数据库玩家列表 §6==========");
        sender.sendMessage("§7共 " + players.size() + " 名玩家");
        sender.sendMessage("");

        for (java.util.Map<String, Object> player : players) {
            String name = (String) player.get("name");
            String firstIp = (String) player.get("first_ip");
            String ip = (String) player.get("ip");
            int loginCount = (Integer) player.get("login_count");

            sender.sendMessage("§f" + name + " §7| 注册IP: §f" + (firstIp != null ? firstIp : "未知")
                    + " §7| 当前IP: §f" + ip + " §7| 登录次数: §f" + loginCount);
        }

        sender.sendMessage("§6================================");
    }

    /**
     * 处理 info 命令：查询指定玩家的全部信息
     */
    private void handleInfo(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak info <玩家>");
            return;
        }

        String playerName = args[1];

        // 查询 player_ips 表中的信息
        java.util.Map<String, Object> ipInfo = databaseManager.getPlayerIpInfo(playerName);

        // 查询 player_stats 表中的统计信息
        org.bukkit.OfflinePlayer offlinePlayer = org.bukkit.Bukkit.getOfflinePlayer(playerName);
        PlayerStats stats = null;
        if (offlinePlayer.hasPlayedBefore()) {
            stats = databaseManager.getPlayerStats(offlinePlayer.getUniqueId());
        }

        if (ipInfo == null && stats == null) {
            sender.sendMessage("§c未找到玩家: " + playerName);
            return;
        }

        sender.sendMessage("§6========== §e玩家信息: §f" + playerName + " §6==========");

        // IP 信息
        if (ipInfo != null) {
            sender.sendMessage("§7[IP记录]");
            sender.sendMessage("§7  UUID: §f" + ipInfo.get("uuid"));
            sender.sendMessage("§7  注册IP (first_ip): §f" + (ipInfo.get("first_ip") != null ? ipInfo.get("first_ip") : "未知"));
            sender.sendMessage("§7  当前IP: §f" + ipInfo.get("ip"));

            long firstLoginTime = (Long) ipInfo.get("first_login_time");
            long lastLoginTime = (Long) ipInfo.get("last_login_time");
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

            sender.sendMessage("§7  首次登录: §f" + (firstLoginTime > 0 ? sdf.format(new java.util.Date(firstLoginTime)) : "未知"));
            sender.sendMessage("§7  最后登录: §f" + (lastLoginTime > 0 ? sdf.format(new java.util.Date(lastLoginTime)) : "未知"));
            sender.sendMessage("§7  登录次数: §f" + ipInfo.get("login_count"));
        } else {
            sender.sendMessage("§7[IP记录] §c无记录");
        }

        sender.sendMessage("");

        // 统计信息
        if (stats != null) {
            sender.sendMessage("§7[游戏统计]");
            long playTime = stats.getPlayTime();
            long hours = playTime / 3600;
            long minutes = (playTime % 3600) / 60;
            long seconds = playTime % 60;
            sender.sendMessage("§7  游戏时长: §f" + hours + "小时 " + minutes + "分 " + seconds + "秒");
            sender.sendMessage("§7  击杀数: §f" + stats.getKills());
            sender.sendMessage("§7  死亡数: §f" + stats.getDeaths());
            sender.sendMessage("§7  K/D: §f" + String.format("%.2f", stats.getDeaths() > 0 ? (double) stats.getKills() / stats.getDeaths() : stats.getKills()));
            sender.sendMessage("§7  名字颜色: §f" + stats.getNameColor());
            sender.sendMessage("§7  消息颜色: §f" + stats.getMessageColor());
            sender.sendMessage("§7  禁言状态: §f" + (stats.isMuted() ? "§c已禁言" : "§a正常"));
        } else {
            sender.sendMessage("§7[游戏统计] §c无记录");
        }

        sender.sendMessage("§6================================");
    }

    /**
     * 处理 listall 命令：列出 player_stats 中所有玩家（包含没有IP记录的）
     */
    private void handleListAll(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }

        java.util.List<java.util.Map<String, Object>> players = databaseManager.getAllStatsPlayers();

        if (players.isEmpty()) {
            sender.sendMessage("§e数据库中暂无玩家记录。");
            return;
        }

        sender.sendMessage("§6========== §e所有玩家列表 §6==========");
        sender.sendMessage("§7共 " + players.size() + " 名玩家（包含统计记录）");
        sender.sendMessage("");

        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

        for (java.util.Map<String, Object> player : players) {
            String name = (String) player.get("name");
            String firstIp = (String) player.get("first_ip");
            String ip = (String) player.get("ip");
            int loginCount = (Integer) player.get("login_count");
            long playTime = (Long) player.get("play_time");
            int kills = (Integer) player.get("kills");
            int deaths = (Integer) player.get("deaths");
            boolean isMuted = (Boolean) player.get("is_muted");

            long hours = playTime / 3600;
            long minutes = (playTime % 3600) / 60;

            StringBuilder line = new StringBuilder();
            line.append("§f").append(name);
            line.append(" §7| 注册IP: §f").append(firstIp != null ? firstIp : "无");
            line.append(" §7| 当前IP: §f").append(ip != null ? ip : "无");
            line.append(" §7| 登录: §f").append(loginCount);
            line.append(" §7| 时长: §f").append(hours).append("h").append(minutes).append("m");
            line.append(" §7| K/D: §f").append(kills).append("/").append(deaths);
            if (isMuted) {
                line.append(" §c[禁言]");
            }

            sender.sendMessage(line.toString());
        }

        sender.sendMessage("§6================================");
    }

    /**
     * 处理跟随玩家命令
     */
    private void handleFollow(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return;
        }
        
        if (!sender.hasPermission("orcak.admin.follow")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }
        
        Player admin = (Player) sender;
        
        // 如果已经正在跟随，取消跟随
        if (followTasks.containsKey(admin.getUniqueId())) {
            stopFollowing(admin);
            sender.sendMessage("§a已停止跟随。");
            return;
        }
        
        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak follow <玩家>");
            sender.sendMessage("§7再次执行该命令可停止跟随");
            return;
        }
        
        String playerName = args[1];
        Player targetPlayer = Bukkit.getPlayer(playerName);
        
        if (targetPlayer == null || !targetPlayer.isOnline()) {
            sender.sendMessage("§c玩家 " + playerName + " 不在线。");
            return;
        }
        
        // 开始跟随
        startFollowing(admin, targetPlayer);
        sender.sendMessage("§a开始跟随玩家: " + targetPlayer.getName());
        sender.sendMessage("§7再次执行 /orcak follow 可停止跟随");
    }
    
    /**
     * 开始跟随目标玩家
     */
    private void startFollowing(Player admin, Player target) {
        // 如果已经有跟随任务，先取消
        if (followTasks.containsKey(admin.getUniqueId())) {
            stopFollowing(admin);
        }
        
        // 创建定时任务，每2tick更新位置（平衡流畅度和性能）
        Object task;
        if (plugin.isFolia()) {
            // 在目标玩家所属区域读取位置，再通过 teleportAsync 跨区传送管理员
            final org.bukkit.Location initialAdminLocation = admin.getLocation().clone();
            task = target.getScheduler().runAtFixedRate(
                plugin,
                (t) -> {
                    if (!admin.isOnline() || !target.isOnline()) {
                        stopFollowing(admin);
                        return;
                    }
                    org.bukkit.Location targetLocation = target.getLocation().clone();
                    targetLocation.add(0, 3, 0);
                    targetLocation.setYaw(initialAdminLocation.getYaw());
                    targetLocation.setPitch(initialAdminLocation.getPitch());
                    admin.teleportAsync(targetLocation);
                },
                () -> stopFollowing(admin),
                2L,
                2L
            );
        } else {
            // 普通 Bukkit 环境
            task = Bukkit.getScheduler().runTaskTimer(
                plugin,
                () -> teleportAbovePlayer(admin, target),
                2L,  // 初始延迟 2 tick
                2L   // 每 2 tick 执行一次（每秒30次）
            );
        }
        
        followTasks.put(admin.getUniqueId(), task);
        
        // 记录日志
        plugin.getLogger().info("[Follow] " + admin.getName() + " 开始跟随 " + target.getName());
    }
    
    /**
     * 停止跟随
     */
    private void stopFollowing(Player admin) {
        Object task = followTasks.remove(admin.getUniqueId());
        if (task != null) {
            // 根据任务类型取消
            if (task instanceof BukkitTask) {
                ((BukkitTask) task).cancel();
            } else if (task instanceof ScheduledTask) {
                // Folia ScheduledTask
                ((ScheduledTask) task).cancel();
            }
            plugin.getLogger().info("[Follow] " + admin.getName() + " 已停止跟随");
        }
    }
    
    /**
     * 清理所有跟随任务（插件禁用时调用）
     */
    public void cleanupAllFollowTasks() {
        for (Map.Entry<UUID, Object> entry : followTasks.entrySet()) {
            Object task = entry.getValue();
            if (task instanceof BukkitTask) {
                ((BukkitTask) task).cancel();
            } else if (task instanceof ScheduledTask) {
                ((ScheduledTask) task).cancel();
            }
        }
        followTasks.clear();
        plugin.getLogger().info("[Follow] 已清理所有跟随任务");
    }
    
    /**
     * 如果玩家正在跟随，则停止跟随（供监听器调用）
     */
    public void stopFollowingIfActive(Player player) {
        if (followTasks.containsKey(player.getUniqueId())) {
            stopFollowing(player);
        }
    }
    
    /**
     * 检查玩家是否正在跟随（供监听器调用）
     */
    public static boolean isFollowing(Player player) {
        // 注意：这里需要访问实例的 followTasks，所以这个方法不太合适
        // 改为在 OrcakCommand 实例中维护
        return false;  // 简化处理
    }
    
    /**
     * 获取插件实例（供监听器调用）
     */
    public static Orcak getPlugin() {
        return pluginInstance;
    }
    
    /**
     * 传送到玩家头顶3格
     */
    private void teleportAbovePlayer(Player admin, Player target) {
        if (!admin.isOnline() || !target.isOnline()) {
            stopFollowing(admin);
            return;
        }
        
        // 计算目标位置：玩家位置 + 3格高度
        org.bukkit.Location targetLocation = target.getLocation().clone();
        targetLocation.add(0, 3, 0);
        
        // 保持管理员的yaw和pitch（视角方向）
        targetLocation.setYaw(admin.getLocation().getYaw());
        targetLocation.setPitch(admin.getLocation().getPitch());
        
        // 传送
        if (plugin.isFolia()) {
            admin.teleportAsync(targetLocation);
        } else {
            admin.teleport(targetLocation);
        }
    }
    
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            // 补全子命令: sync, set, color, mute, unmute, muteall, say, follow, gamemode, reload, help
            List<String> subCommands = new ArrayList<>();
            subCommands.add("sync");
            subCommands.add("set");
            subCommands.add("color");
            subCommands.add("mute");
            subCommands.add("unmute");
            subCommands.add("muteall");
            subCommands.add("say");
            subCommands.add("follow");
            subCommands.add("gamemode");
            subCommands.add("reload");
            subCommands.add("list");
            subCommands.add("listall");
            subCommands.add("info");
            subCommands.add("lockpos");
            subCommands.add("unlockpos");
            subCommands.add("addbanned");
            subCommands.add("removebanned");
            subCommands.add("listbanned");
            subCommands.add("fill");
            subCommands.add("migrate");
            subCommands.add("delete");
            subCommands.add("gui");
            subCommands.add("unban");
            subCommands.add("adjustban");
            subCommands.add("title");
            subCommands.add("ground");
            subCommands.add("help");
            return subCommands.stream()
                    .filter(s -> s.toLowerCase().startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());
        } else if (args.length == 2) {
            if (args[0].equalsIgnoreCase("gamemode")) {
                // 补全 lock/unlock
                List<String> actions = new ArrayList<>();
                actions.add("lock");
                actions.add("unlock");
                return actions.stream()
                        .filter(a -> a.startsWith(args[1].toLowerCase()))
                        .collect(Collectors.toList());
            }
        } else if (args.length == 3) {
            if (args[0].equalsIgnoreCase("sync") || args[0].equalsIgnoreCase("set")) {
                // 补全玩家名称
                String partialName = args[args.length - 1].toLowerCase();
                return Bukkit.getOnlinePlayers().stream()
                        .map(Player::getName)
                        .filter(name -> name.toLowerCase().startsWith(partialName))
                        .collect(Collectors.toList());
            } else if (args[0].equalsIgnoreCase("color")) {
                // 补全颜色代码
                List<String> colors = new ArrayList<>();
                colors.add("&0"); colors.add("&1"); colors.add("&2"); colors.add("&3");
                colors.add("&4"); colors.add("&5"); colors.add("&6"); colors.add("&7");
                colors.add("&8"); colors.add("&9"); colors.add("&a"); colors.add("&b");
                colors.add("&c"); colors.add("&d"); colors.add("&e"); colors.add("&f");
                return colors.stream()
                        .filter(c -> c.startsWith(args[args.length - 1]))
                        .collect(Collectors.toList());
            } else if (args[0].equalsIgnoreCase("mute") || args[0].equalsIgnoreCase("unmute") ||
                       args[0].equalsIgnoreCase("say") || args[0].equalsIgnoreCase("follow") ||
                    args[0].equalsIgnoreCase("info") || args[0].equalsIgnoreCase("ground")) {
                // 补全玩家名称
                String partialName = args[args.length - 1].toLowerCase();
                return Bukkit.getOnlinePlayers().stream()
                        .map(Player::getName)
                        .filter(name -> name.toLowerCase().startsWith(partialName))
                        .collect(Collectors.toList());
            } else if (args[0].equalsIgnoreCase("gamemode")) {
                if (args[1].equalsIgnoreCase("lock") || args[1].equalsIgnoreCase("unlock")) {
                    // 补全玩家名称
                    String partialName = args[2].toLowerCase();
                    return Bukkit.getOnlinePlayers().stream()
                            .map(Player::getName)
                            .filter(name -> name.toLowerCase().startsWith(partialName))
                            .collect(Collectors.toList());
                }
            }
        } else if (args.length == 4) {
            if (args[0].equalsIgnoreCase("set")) {
                // 补全字段名
                List<String> fields = new ArrayList<>();
                fields.add("playtime");
                fields.add("kills");
                fields.add("deaths");
                return fields.stream()
                        .filter(f -> f.toLowerCase().startsWith(args[3].toLowerCase()))
                        .collect(Collectors.toList());
            } else if (args[0].equalsIgnoreCase("gamemode") && args[1].equalsIgnoreCase("lock")) {
                // 补全游戏模式
                List<String> modes = new ArrayList<>();
                modes.add("survival");
                modes.add("creative");
                modes.add("adventure");
                modes.add("spectator");
                return modes.stream()
                        .filter(m -> m.startsWith(args[3].toLowerCase()))
                        .collect(Collectors.toList());
            }
        }
        
        return new ArrayList<>();
    }

    /**
     * 处理数据库迁移命令
     */
    private void handleMigrate(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.migrate")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak migrate <sqlite|mysql>");
            sender.sendMessage("§7将当前数据库数据迁移到目标数据库类型");
            sender.sendMessage("§7示例: /orcak migrate mysql - 从SQLite迁移到MySQL");
            sender.sendMessage("§7示例: /orcak migrate sqlite - 从MySQL迁移到SQLite");
            return;
        }

        String targetType = args[1].toLowerCase();
        if (!targetType.equals("sqlite") && !targetType.equals("mysql")) {
            sender.sendMessage("§c不支持的数据库类型: " + targetType);
            sender.sendMessage("§7用法: /orcak migrate <sqlite|mysql>");
            return;
        }
        String currentType = databaseManager.getDatabaseType();

        if (targetType.equalsIgnoreCase(currentType)) {
            sender.sendMessage("§c目标数据库类型与当前类型相同，无需迁移！");
            return;
        }

        sender.sendMessage("§e正在准备数据库迁移...");
        sender.sendMessage("§7当前数据库: §f" + currentType);
        sender.sendMessage("§7目标数据库: §f" + targetType);

        // 创建目标数据库配置
        java.util.Map<String, Object> dbConfig = new java.util.HashMap<>();
        if (targetType.equals("mysql")) {
            org.bukkit.configuration.file.FileConfiguration config = plugin.getConfigManager().getConfig();
            dbConfig.put("host", config.getString("database.mysql.host", "localhost"));
            dbConfig.put("port", config.getInt("database.mysql.port", 3306));
            dbConfig.put("database", config.getString("database.mysql.database", "orcak"));
            dbConfig.put("username", config.getString("database.mysql.username", "root"));
            dbConfig.put("password", config.getString("database.mysql.password", ""));
            dbConfig.put("use-ssl", config.getBoolean("database.mysql.use-ssl", false));
        }

        // 在异步线程中执行迁移，避免阻塞主线程
        if (plugin.isFolia()) {
            Bukkit.getAsyncScheduler().runNow(plugin, (task) -> {
                performMigration(sender, targetType, dbConfig);
            });
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                performMigration(sender, targetType, dbConfig);
            });
        }
    }

    private void performMigration(CommandSender sender, String targetType, java.util.Map<String, Object> dbConfig) {
        Database targetDatabase = null;
        try {
            // 创建目标数据库实例
            targetDatabase = DatabaseFactory.createDatabase(plugin, targetType, dbConfig);

            if (!targetDatabase.isHealthy()) {
                throw new IllegalStateException("目标数据库连接失败，请检查配置");
            }

            runForSender(sender, () -> sender.sendMessage("§e正在导出当前数据库数据..."));

            java.util.List<PlayerStatsData> allData = databaseManager.exportAllPlayerStats();

            runForSender(sender, () -> {
                sender.sendMessage("§a已导出 §f" + allData.size() + " §a条玩家数据");
                sender.sendMessage("§e正在导入到目标数据库...");
            });

            // 导入到目标数据库
            int imported = targetDatabase.importPlayerStats(allData);
            if (imported != allData.size()) {
                throw new IllegalStateException("仅成功导入 " + imported + "/" + allData.size() + " 条数据，请勿切换数据库");
            }

            runForSender(sender, () -> {
                sender.sendMessage("§a数据库迁移完成！");
                sender.sendMessage("§a成功迁移 §f" + imported + " §a条玩家数据");
                sender.sendMessage("§7请修改配置文件中的 database.type 为 §f" + targetType + " §7并重启服务器以使用新数据库");
            });

            plugin.getLogger().info("数据库迁移完成: " + databaseManager.getDatabaseType() + " -> " + targetType + ", 共迁移 " + imported + " 条数据");

        } catch (Exception e) {
            runForSender(sender, () -> sender.sendMessage("§c数据库迁移失败: " + e.getMessage()));
            plugin.getLogger().severe("数据库迁移失败: " + e.getMessage());
            e.printStackTrace();
        } finally {
            if (targetDatabase != null) {
                targetDatabase.close();
            }
        }
    }

    /**
     * 将通知任务调度到命令发送者所属的线程。
     */
    private void runForSender(CommandSender sender, Runnable action) {
        if (!plugin.isFolia()) {
            Bukkit.getScheduler().runTask(plugin, action);
            return;
        }

        if (sender instanceof Player) {
            ((Player) sender).getScheduler().run(plugin, task -> action.run(), null);
        } else {
            Bukkit.getGlobalRegionScheduler().run(plugin, task -> action.run());
        }
    }

    /**
     * 处理 GUI 子命令
     */
    private void handleGui(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return;
        }

        if (!sender.hasPermission("orcak.admin")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }

        Player player = (Player) sender;
        plugin.getGuiManager().openMainPanel(player);
    }

    /**
     * 处理 title 子命令 - 管理员设置玩家称号
     */
    private void handleTitle(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.title")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return;
        }

        Player admin = (Player) sender;

        if (args.length < 2) {
            // 无参数 - 打开自己的称号选择器
            plugin.getGuiManager().openTitleSelector(admin, admin, true);
            return;
        }

        // 有参数 - 为指定玩家打开称号选择器
        String targetName = args[1];
        Player target = Bukkit.getPlayer(targetName);

        if (target == null || !target.isOnline()) {
            sender.sendMessage("§c玩家 " + targetName + " 不在线。");
            return;
        }

        plugin.getGuiManager().openTitleSelector(admin, target, true);
        sender.sendMessage("§a已打开玩家 " + target.getName() + " 的称号设置界面。");
    }

    /**
     * 处理 crash 子命令
     */
    private void handleCrash(CommandSender sender, String[] args) {
        // 检查反击功能是否启用
        boolean enabled = plugin.getConfigManager().getConfig().getBoolean("anti-attack.enabled", false);
        if (!enabled) {
            sender.sendMessage("§c反击功能未启用！");
            return;
        }

        String requiredPermission = plugin.getConfigManager().getConfig()
            .getString("anti-attack.permission", "orcak.anti-attack");
        if (requiredPermission == null || requiredPermission.isBlank()) {
            requiredPermission = "orcak.anti-attack";
        }
        if (!sender.hasPermission(requiredPermission)) {
            sender.sendMessage("§c你没有执行反击的权限。");
            return;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak crash <玩家名> [模式]");
            sender.sendMessage("§7模式: book (书与笔漏洞), nbt (NBT溢出), payload (CustomPayload)");
            return;
        }

        String targetName = args[1];
        Player target = Bukkit.getPlayer(targetName);
        if (target == null) {
            sender.sendMessage("§c玩家 " + targetName + " 不在线！");
            return;
        }

        String mode = args.length > 2 ? args[2].toLowerCase() : "book";

        // 执行反击
        boolean success = executeAttack(target, mode);

        if (success) {
            sender.sendMessage("§a已对玩家 " + targetName + " 执行反击！模式: " + mode);
            if (plugin.getConfigManager().getConfig().getBoolean("anti-attack.log-actions", true)) {
                plugin.getLogger().info("管理员 " + sender.getName() + " 对玩家 " + targetName + " 执行了反击，模式: " + mode);
            }
        } else {
            sender.sendMessage("§c反击失败！");
        }
    }

    /**
     * 执行数据包攻击
     */
    private boolean executeAttack(Player target, String mode) {
        if (!target.isOnline()) {
            return false;
        }

        try {
            switch (mode) {
                case "book":
                    sendBookCrashPacket(target);
                    break;
                case "nbt":
                    sendNbtCrashPacket(target);
                    break;
                case "payload":
                    sendPayloadCrashPacket(target);
                    break;
                default:
                    sendBookCrashPacket(target);
            }
            return true;
        } catch (Exception e) {
            plugin.getLogger().severe("反击执行失败: " + e.getMessage());
            return false;
        }
    }

    /**
     * 发送书与笔崩溃数据包
     */
    private void sendBookCrashPacket(Player player) {
        try {
            // 使用 kickPlayer 发送超大消息来崩溃客户端
            String crashMessage = generateCrashMessage();
            player.kickPlayer(crashMessage);
            plugin.getLogger().info("书与笔攻击已执行（通过kickPlayer发送超大消息）");
        } catch (Exception e) {
            plugin.getLogger().warning("书与笔攻击失败: " + e.getMessage());
        }
    }

    /**
     * 发送 NBT 溢出数据包
     */
    private void sendNbtCrashPacket(Player player) {
        try {
            // 使用 kickPlayer 发送超大消息来崩溃客户端
            String crashMessage = generateCrashMessage();
            player.kickPlayer(crashMessage);
            plugin.getLogger().info("NBT溢出攻击已执行（通过kickPlayer发送超大消息）");
        } catch (Exception e) {
            plugin.getLogger().warning("NBT溢出攻击失败: " + e.getMessage());
        }
    }

    /**
     * 发送 CustomPayload 崩溃数据包
     */
    private void sendPayloadCrashPacket(Player player) {
        try {
            // 使用 kickPlayer 发送超大消息来崩溃客户端
            String crashMessage = generateCrashMessage();
            player.kickPlayer(crashMessage);
            plugin.getLogger().info("Payload攻击已执行（通过kickPlayer发送超大消息）");
        } catch (Exception e) {
            plugin.getLogger().warning("Payload攻击失败: " + e.getMessage());
        }
    }

    /**
     * 生成用于崩溃客户端的超大消息
     * 使用大量颜色代码和特殊字符来触发客户端解析崩溃
     */
    private String generateCrashMessage() {
        StringBuilder sb = new StringBuilder();
        
        // 添加颜色代码序列来触发解析问题
        String colorCodes = "§0§1§2§3§4§5§6§7§8§9§a§b§c§d§e§f";
        
        // 重复颜色代码多次
        for (int i = 0; i < 1000; i++) {
            sb.append(colorCodes);
        }
        
        // 添加大量特殊字符
        for (int i = 0; i < 5000; i++) {
            sb.append('\u0000'); // 空字符
            sb.append('\u0001');
            sb.append('\u0002');
        }
        
        // 添加大量重复字符
        for (int i = 0; i < 10000; i++) {
            sb.append('X');
        }
        
        return sb.toString();
    }
    
    /**
     * 处理锁定玩家坐标命令
     */
    private void handleLockPos(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.lockpos")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }
        
        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak lockpos <玩家> [x] [y] [z] [世界]");
            sender.sendMessage("§7不指定坐标时锁定玩家当前坐标，指定坐标时锁定到指定坐标");
            sender.sendMessage("§7示例: /orcak lockpos Steve (锁定到当前坐标)");
            sender.sendMessage("§7示例: /orcak lockpos Steve 100 64 200 world (锁定到指定坐标)");
            return;
        }
        
        String playerName = args[1];
        Player targetPlayer = Bukkit.getPlayer(playerName);
        
        if (targetPlayer == null || !targetPlayer.isOnline()) {
            sender.sendMessage("§c玩家 " + playerName + " 不在线。");
            return;
        }
        
        if (args.length == 2) {
            // 锁定到玩家当前坐标
            org.bukkit.Location currentLocation = targetPlayer.getLocation();
            plugin.lockPlayerPosition(targetPlayer, currentLocation);
            
            sender.sendMessage("§a已锁定玩家 " + targetPlayer.getName() + " 的坐标到当前位置: " + 
                              "X:" + String.format("%.2f", currentLocation.getX()) + 
                              ", Y:" + String.format("%.2f", currentLocation.getY()) + 
                              ", Z:" + String.format("%.2f", currentLocation.getZ()) + 
                              ", 世界:" + currentLocation.getWorld().getName());
            targetPlayer.sendMessage("§c你的坐标已被管理员锁定，无法移动！");
            
        } else if (args.length >= 5) {
            // 锁定到指定坐标
            double x, y, z;
            String worldName;
            
            try {
                x = Double.parseDouble(args[2]);
                y = Double.parseDouble(args[3]);
                z = Double.parseDouble(args[4]);
                worldName = args.length >= 6 ? args[5] : targetPlayer.getWorld().getName();
            } catch (NumberFormatException e) {
                sender.sendMessage("§c坐标必须为数字。");
                return;
            }
            
            org.bukkit.World world = Bukkit.getWorld(worldName);
            if (world == null) {
                sender.sendMessage("§c世界 " + worldName + " 不存在。");
                return;
            }
            
            org.bukkit.Location targetLocation = new org.bukkit.Location(world, x, y, z, 
                                                                       targetPlayer.getLocation().getYaw(), 
                                                                       targetPlayer.getLocation().getPitch());
            plugin.lockPlayerPosition(targetPlayer, targetLocation);
            
            sender.sendMessage("§a已锁定玩家 " + targetPlayer.getName() + " 的坐标到: " + 
                              "X:" + String.format("%.2f", x) + 
                              ", Y:" + String.format("%.2f", y) + 
                              ", Z:" + String.format("%.2f", z) + 
                              ", 世界:" + worldName);
            targetPlayer.sendMessage("§c你的坐标已被管理员锁定到指定位置，无法移动！");
            
            // 将玩家传送到指定位置
            if (plugin.isFolia()) {
                targetPlayer.teleportAsync(targetLocation);
            } else {
                targetPlayer.teleport(targetLocation);
            }
            
        } else {
            sender.sendMessage("§c参数数量错误。");
            sender.sendMessage("§7用法: /orcak lockpos <玩家> [x] [y] [z] [世界]");
            return;
        }
        
        plugin.getLogger().info("[LockPos] " + sender.getName() + " 锁定了 " + targetPlayer.getName() + " 的坐标");
    }
    
    /**
     * 处理解锁玩家坐标命令
     */
    private void handleUnlockPos(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.lockpos")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }
        
        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak unlockpos <玩家>");
            sender.sendMessage("§7解除对指定玩家的位置锁定");
            return;
        }
        
        String playerName = args[1];
        Player targetPlayer = Bukkit.getPlayer(playerName);
        
        if (targetPlayer == null || !targetPlayer.isOnline()) {
            sender.sendMessage("§c玩家 " + playerName + " 不在线。");
            return;
        }
        
        // 检查玩家是否被锁定
        if (!plugin.isPlayerPositionLocked(targetPlayer)) {
            sender.sendMessage("§c玩家 " + playerName + " 的位置未被锁定。");
            return;
        }
        
        // 解锁玩家位置
        plugin.unlockPlayerPosition(targetPlayer);
        
        sender.sendMessage("§a已解锁玩家 " + targetPlayer.getName() + " 的位置锁定。");
        targetPlayer.sendMessage("§a管理员已解锁你的位置锁定，你现在可以自由移动了。");
        
        plugin.getLogger().info("[UnlockPos] " + sender.getName() + " 解锁了 " + targetPlayer.getName() + " 的位置锁定");
    }

    /**
     * 创建 SetSlot 数据包
     */
    private Object createSetSlotPacket(byte[] nbtData) throws Exception {
        Class<?> packetClass = Class.forName("net.minecraft.network.protocol.game.ServerboundSetSlotPacket");
        // 构造参数：windowId, slot, itemStack
        return packetClass.getConstructor(int.class, int.class, Class.forName("net.minecraft.world.item.ItemStack"))
                .newInstance(0, 0, createMaliciousItemStack(nbtData));
    }

    /**
     * 创建恶意物品栈
     */
    private Object createMaliciousItemStack(byte[] nbtData) throws Exception {
        Class<?> itemStackClass = Class.forName("net.minecraft.world.item.ItemStack");
        Object stack = itemStackClass.getConstructor().newInstance();
        // 设置恶意 NBT
        return stack;
    }
    
    /**
     * 处理添加违禁物品命令
     */
    private void handleAddBannedItem(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.banneditem")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return;
        }

        Player player = (Player) sender;
        ItemStack item = player.getInventory().getItemInMainHand();

        if (item == null || item.getType() == org.bukkit.Material.AIR) {
            sender.sendMessage("§c请手持要添加的物品！");
            return;
        }

        // 使用新的管理器添加
        boolean success = plugin.getBannedItemsManager().addBannedItem(item);

        if (success) {
            sender.sendMessage("§a已将物品 §f" + item.getType().name() + " §a添加到违禁物品列表！");
            plugin.getLogger().info("[违禁物品] " + sender.getName() + " 添加了违禁物品: " + item.getType().name());
        } else {
            sender.sendMessage("§c该物品已在违禁物品列表中！");
        }
    }
    
    /**
     * 处理移除违禁物品命令
     */
    private void handleRemoveBannedItem(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.banneditem")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak removebanned <索引>");
            sender.sendMessage("§7使用 /orcak listbanned 查看所有违禁物品及其索引");
            return;
        }

        int index;
        try {
            index = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            sender.sendMessage("§c索引必须为数字！");
            return;
        }

        // 使用新的管理器移除
        ItemStack removedItem = plugin.getBannedItemsManager().removeBannedItem(index);

        if (removedItem != null) {
            sender.sendMessage("§a已从违禁物品列表中移除: §f" + removedItem.getType().name());
            plugin.getLogger().info("[违禁物品] " + sender.getName() + " 移除了违禁物品: " + removedItem.getType().name());
        } else {
            sender.sendMessage("§c无效的索引！范围: 0 - " + (plugin.getBannedItemsManager().getBannedItemCount() - 1));
        }
    }
    
    /**
     * 处理列出违禁物品命令
     */
    private void handleListBannedItems(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.banneditem")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }

        int count = plugin.getBannedItemsManager().getBannedItemCount();

        if (count == 0) {
            sender.sendMessage("§e违禁物品列表为空。");
            return;
        }

        sender.sendMessage("§6========== §e违禁物品列表 §6==========");
        sender.sendMessage("§7共 " + count + " 个违禁物品");
        sender.sendMessage("");

        for (int i = 0; i < count; i++) {
            ItemStack item = plugin.getBannedItemsManager().getBannedItem(i);
            String itemName = item != null ? item.getType().name() : "未知物品";
            sender.sendMessage("§f[" + i + "] §7- §f" + itemName);
        }
    }
    
    /**
     * 处理 fill 子命令 - 无方块数量限制的填充
     */
    private void handleFill(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.fill")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }
        
        // 构建 fill 命令的参数（去掉 "fill" 子命令本身）
        String[] fillArgs = new String[args.length - 1];
        System.arraycopy(args, 1, fillArgs, 0, args.length - 1);
        
        // 调用 FillCommand 的逻辑
        FillCommand fillCommand = new FillCommand(plugin);
        fillCommand.onCommand(sender, null, "fill", fillArgs);
    }

    /**
     * 处理删除玩家数据命令
     */
    private void handleDelete(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.delete")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak delete <玩家>");
            sender.sendMessage("§7从数据库中永久删除指定玩家的所有数据");
            sender.sendMessage("§c警告: 此操作不可恢复！");
            return;
        }

        String playerName = args[1];
        OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerName);

        if (!offlinePlayer.hasPlayedBefore()) {
            sender.sendMessage("§c未找到玩家：" + playerName);
            return;
        }

        // 确认删除
        boolean success = databaseManager.deletePlayerStats(offlinePlayer.getUniqueId());

        if (success) {
            sender.sendMessage("§a已成功删除玩家 " + playerName + " 的所有数据！");
            plugin.getLogger().info("[Delete] " + sender.getName() + " 删除了玩家 " + playerName + " 的数据");
        } else {
            sender.sendMessage("§c删除失败，请查看控制台日志。");
        }
    }

    /**
     * 处理解封命令
     */
    private void handleUnban(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.unban")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak unban <玩家>");
            return;
        }

        String playerName = args[1];
        boolean success = tempBanManager.unbanPlayer(playerName);

        if (success) {
            sender.sendMessage("§a已成功解封玩家: " + playerName);
            plugin.getLogger().info("[Unban] " + sender.getName() + " 解封了 " + playerName);
        } else {
            sender.sendMessage("§c玩家 " + playerName + " 未被封禁或解封失败。");
        }
    }

    /**
     * 处理调整封禁时间命令
     */
    private void handleAdjustBan(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.adjustban")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }

        if (args.length < 3) {
            sender.sendMessage("§c用法: /orcak adjustban <玩家> <分钟>");
            sender.sendMessage("§7将封禁时间调整为指定分钟数，0表示解封");
            return;
        }

        String playerName = args[1];
        int minutes;
        try {
            minutes = Integer.parseInt(args[2]);
        } catch (NumberFormatException e) {
            sender.sendMessage("§c分钟数必须为整数。");
            return;
        }

        boolean success = tempBanManager.adjustBanTime(playerName, minutes);

        if (success) {
            if (minutes <= 0) {
                sender.sendMessage("§a已解封玩家: " + playerName);
            } else {
                sender.sendMessage("§a已将玩家 " + playerName + " 的封禁时间调整为 " + minutes + " 分钟");
            }
            plugin.getLogger().info("[AdjustBan] " + sender.getName() + " 调整 " + playerName + " 封禁时间为 " + minutes + " 分钟");
        } else {
            sender.sendMessage("§c操作失败，玩家 " + playerName + " 可能未被本插件封禁。");
        }
    }

    /**
     * 处理 ground 子命令 - 将玩家强制拉回地面
     * 拉回后持续检测玩家是否落地，未落地则继续拉回并施加伤害；
     * 时间窗口内拉回次数超过阈值时：若开启 lock-on-exceed 则锁定玩家位置并延时结算伤害，
     * 否则直接停止拉回并结算伤害，使玩家只保留指定血量
     */
    private void handleGround(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin")) {
            sender.sendMessage("§c你没有权限执行此操作。");
            return;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak ground <玩家>");
            return;
        }

        String playerName = args[1];
        Player targetPlayer = Bukkit.getPlayer(playerName);

        if (targetPlayer == null || !targetPlayer.isOnline()) {
            sender.sendMessage("§c玩家 " + playerName + " 不在线。");
            return;
        }

        // 如果该玩家已有进行中的拉回监控或临时锁，先安全清理再重新开始
        UUID targetId = targetPlayer.getUniqueId();
        stopGroundTask(targetId);
        groundPullTimestamps.remove(targetId);
        releaseGroundLock(targetId, false);

        if (plugin.getFlyCommand() != null && plugin.getFlyCommand().stopFlightForGround(targetPlayer)) {
            targetPlayer.sendMessage("§e你的 /fly 飞行已被 Ground 处理结束。");
        }

        long interval = plugin.getConfigManager().getConfig().getLong("ground-command.check-interval-ticks", 5L);
        if (interval < 1L) {
            interval = 1L;
        }

        if (plugin.isFolia()) {
            // Folia 环境：使用玩家区域调度器
            ScheduledTask task = targetPlayer.getScheduler().runAtFixedRate(
                plugin,
                (t) -> groundMonitorTick(sender, targetPlayer),
                null,
                1L,      // 初始延迟 1 tick（先执行第一次拉回）
                interval // 检测间隔
            );
            groundTasks.put(targetPlayer.getUniqueId(), task);
        } else {
            // 普通 Bukkit 环境
            BukkitTask task = Bukkit.getScheduler().runTaskTimer(
                plugin,
                () -> groundMonitorTick(sender, targetPlayer),
                1L,      // 初始延迟 1 tick（先执行第一次拉回）
                interval // 检测间隔
            );
            groundTasks.put(targetPlayer.getUniqueId(), task);
        }
    }

    /**
     * 地面拉回监控任务的单次检测逻辑
     */
    private void groundMonitorTick(CommandSender sender, Player targetPlayer) {
        UUID uuid = targetPlayer.getUniqueId();

        // 玩家离线或已死亡，结束监控并清理临时状态
        if (!targetPlayer.isOnline() || targetPlayer.isDead()) {
            stopGroundTask(uuid);
            groundPullTimestamps.remove(uuid);
            releaseGroundLock(uuid, false);
            return;
        }

        // 玩家已在地面或液体（水/岩浆）中，视为拉回成功，结束监控
        // 注意：拉回落点为水/岩浆时会将玩家拉入液体，此时 isOnGround() 为 false，需单独判断
        if (targetPlayer.isOnGround() || targetPlayer.isInWater() || targetPlayer.isInLava()) {
            stopGroundTask(uuid);
            groundPullTimestamps.remove(uuid);
            return;
        }

        // 玩家不在地面，执行拉回
        boolean pulled = pullPlayerToGround(targetPlayer);
        if (!pulled) {
            // 未找到可拉回的地面，结束监控
            runForSender(sender, () -> sender.sendMessage(
                "§c未找到地面，已停止对玩家 " + targetPlayer.getName() + " 的拉回。"));
            stopGroundTask(uuid);
            groundPullTimestamps.remove(uuid);
            return;
        }

        // 记录本次拉回的时间戳，并清理窗口之外的旧记录
        long now = System.currentTimeMillis();
        long windowMillis = (long) (plugin.getConfigManager().getConfig()
            .getDouble("ground-command.pull-window-seconds", 2.0) * 1000);
        java.util.Deque<Long> timestamps = groundPullTimestamps
            .computeIfAbsent(uuid, k -> new ConcurrentLinkedDeque<>());
        timestamps.addLast(now);
        while (!timestamps.isEmpty() && now - timestamps.peekFirst() > windowMillis) {
            timestamps.pollFirst();
        }

        // 拉回期间持续施加伤害
        applyGroundDamage(targetPlayer);

        // 时间窗口内拉回次数超过阈值，按配置决定是否锁定玩家位置
        int maxPulls = plugin.getConfigManager().getConfig()
            .getInt("ground-command.max-pulls", 6);
        if (timestamps.size() > maxPulls) {
            stopGroundTask(uuid);
            groundPullTimestamps.remove(uuid);

            boolean lockOnExceed = plugin.getConfigManager().getConfig()
                .getBoolean("ground-command.lock-on-exceed", false);
            if (lockOnExceed) {
                triggerGroundLock(sender, targetPlayer);
            } else {
                // 未启用位置锁定：仅停止拉回并结算伤害
                double windowSeconds = plugin.getConfigManager().getConfig()
                    .getDouble("ground-command.pull-window-seconds", 2.0);
                settleGroundHealth(targetPlayer);
                double finalWindowSeconds = windowSeconds;
                runForSender(sender, () -> sender.sendMessage("§e玩家 " + targetPlayer.getName() + " 在 " +
                    finalWindowSeconds + " 秒内被拉回次数过多，已停止拉回。"));
                targetPlayer.sendMessage("§c你短时间内被拉回次数过多，拉回已停止！");
                plugin.getLogger().info("[Ground] " + targetPlayer.getName() +
                    " 拉回次数过多，已停止拉回（未启用位置锁定）");
            }
        }
    }

    /**
     * 将玩家向下拉回最近的地面/液体
     * @return 是否成功拉回
     */
    private boolean pullPlayerToGround(Player targetPlayer) {
        org.bukkit.Location currentLoc = targetPlayer.getLocation();
        org.bukkit.World world = currentLoc.getWorld();

        // 从玩家当前Y坐标向下查找最近的地面或液体（水/岩浆）
        int foundY = -1;
        boolean isLiquid = false;
        for (int y = (int) currentLoc.getY(); y >= world.getMinHeight(); y--) {
            org.bukkit.block.Block block = world.getBlockAt((int) currentLoc.getX(), y, (int) currentLoc.getZ());
            if (block.getType() != org.bukkit.Material.AIR) {
                foundY = y;
                org.bukkit.Material type = block.getType();
                // 判断落点是否为液体（水/岩浆）
                isLiquid = type == org.bukkit.Material.WATER || type == org.bukkit.Material.LAVA;
                break;
            }
        }

        if (foundY == -1) {
            return false;
        }

        // 创建目标位置（X和Z不变）
        // 固体方块：玩家站在其上方一格；液体方块（水/岩浆）：将玩家直接拉入液体中
        org.bukkit.Location targetLoc = currentLoc.clone();
        targetLoc.setY(isLiquid ? foundY : foundY + 1);

        // 传送玩家
        if (plugin.isFolia()) {
            targetPlayer.teleportAsync(targetLoc);
        } else {
            targetPlayer.teleport(targetLoc);
        }

        return true;
    }

    /**
     * 停止指定玩家的地面拉回监控任务
     */
    private void stopGroundTask(UUID uuid) {
        Object task = groundTasks.remove(uuid);
        if (task instanceof BukkitTask) {
            ((BukkitTask) task).cancel();
        } else if (task instanceof ScheduledTask) {
            ((ScheduledTask) task).cancel();
        }
    }

    /**
     * 拉回次数超过阈值后锁定玩家位置，锁定结束后结算伤害并只保留指定血量
     */
    private void triggerGroundLock(CommandSender sender, Player targetPlayer) {
        double lockSeconds = plugin.getConfigManager().getConfig()
            .getDouble("ground-command.lock-seconds", 10.0);
        UUID targetId = targetPlayer.getUniqueId();
        releaseGroundLock(targetId, false);

        // 只记录本次是否创建了锁；管理员原本已有的锁不能被 Ground 解除
        boolean ownsLock = !plugin.isPlayerPositionLocked(targetPlayer);
        if (ownsLock) {
            plugin.lockPlayerPosition(targetPlayer, targetPlayer.getLocation());
        }

        GroundLockSession session = new GroundLockSession(
            targetId, targetPlayer.getName(), ownsLock);
        groundLockSessions.put(targetId, session);

        double windowSeconds = plugin.getConfigManager().getConfig()
            .getDouble("ground-command.pull-window-seconds", 2.0);
        runForSender(sender, () -> sender.sendMessage("§e玩家 " + targetPlayer.getName() + " 在 " +
            windowSeconds + " 秒内被拉回次数过多，已锁定其位置 " + lockSeconds + " 秒。"));
        targetPlayer.sendMessage("§c你短时间内被拉回次数过多，位置已被锁定！");
        plugin.getLogger().info("[Ground] " + sender.getName() + " 通过 ground 命令处理了 " +
            targetPlayer.getName() + "，临时锁 " + lockSeconds + " 秒");

        long delayTicks = Math.max(1L, (long) (lockSeconds * 20));
        if (plugin.isFolia()) {
            session.task = targetPlayer.getScheduler().runDelayed(plugin,
                (task) -> finishGroundLock(targetId), null, delayTicks);
        } else {
            session.task = Bukkit.getScheduler().runTaskLater(plugin,
                () -> finishGroundLock(targetId), delayTicks);
        }
    }

    /**
     * 锁定结束：只解除本次 Ground 创建的锁，并结算伤害。
     */
    private void finishGroundLock(UUID targetId) {
        GroundLockSession session = groundLockSessions.remove(targetId);
        if (session == null) {
            return;
        }
        if (session.ownsLock) {
            try {
                plugin.unlockPlayerPosition(targetId, session.playerName);
            } catch (RuntimeException e) {
                plugin.getLogger().severe("[Ground] 解除临时位置锁失败: " + e.getMessage());
            }
        }

        Player targetPlayer = Bukkit.getPlayer(targetId);
        if (targetPlayer != null && targetPlayer.isOnline()) {
            settleGroundHealth(targetPlayer);
            targetPlayer.sendMessage(session.ownsLock ? "§e你的位置已解锁。"
                : "§eGround 临时处理已结束，原有位置锁保持不变。");
            plugin.getLogger().info("[Ground] " + targetPlayer.getName() + " 的 Ground 临时锁已结束");
        }
    }

    private void releaseGroundLock(UUID targetId, boolean settleHealth) {
        GroundLockSession session = groundLockSessions.remove(targetId);
        if (session == null) {
            return;
        }
        cancelTask(session.task);
        if (session.ownsLock) {
            try {
                plugin.unlockPlayerPosition(targetId, session.playerName);
            } catch (RuntimeException e) {
                plugin.getLogger().severe("[Ground] 清理临时位置锁失败: " + e.getMessage());
            }
        }

        if (settleHealth) {
            Player targetPlayer = Bukkit.getPlayer(targetId);
            if (targetPlayer != null && targetPlayer.isOnline()) {
                settleGroundHealth(targetPlayer);
            }
        }
    }

    private void cancelTask(Object task) {
        if (task instanceof BukkitTask) {
            ((BukkitTask) task).cancel();
        } else if (task instanceof ScheduledTask) {
            ((ScheduledTask) task).cancel();
        }
    }

    /**
     * 玩家退出时清理跟随、Ground 任务和临时锁。
     */
    public void cleanupPlayerState(Player player) {
        UUID playerId = player.getUniqueId();
        stopFollowingIfActive(player);
        stopGroundTask(playerId);
        groundPullTimestamps.remove(playerId);
        releaseGroundLock(playerId, false);
    }

    /**
     * 插件禁用时取消全部任务并释放 Ground 自己创建的锁。
     */
    public void cleanupAll() {
        cleanupAllFollowTasks();
        for (UUID targetId : new ArrayList<>(groundTasks.keySet())) {
            stopGroundTask(targetId);
        }
        for (UUID targetId : new ArrayList<>(groundLockSessions.keySet())) {
            releaseGroundLock(targetId, false);
        }
        groundPullTimestamps.clear();
    }

    /**
     * 结算伤害：使玩家只保留 ground-command.keep-health 指定的血量（-1 表示不结算）
     */
    private void settleGroundHealth(Player targetPlayer) {
        if (!targetPlayer.isOnline() || targetPlayer.isDead()) {
            return;
        }

        double keepHealth = plugin.getConfigManager().getConfig()
            .getDouble("ground-command.keep-health", 1.0);
        if (keepHealth < 0) {
            return;
        }

        double maxHealth = targetPlayer.getAttribute(
            org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
        double targetHealth = Math.min(keepHealth, maxHealth);
        double currentHealth = targetPlayer.getHealth();
        if (currentHealth > targetHealth) {
            targetPlayer.damage(currentHealth - targetHealth);
        }
    }

    /**
     * Ground 临时锁会话。
     */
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

    /**
     * 拉回后给予玩家伤害（ground-command.damage 可配置，0 表示不造成伤害）
     */
    private void applyGroundDamage(Player targetPlayer) {
        double damage = plugin.getConfigManager().getConfig().getDouble("ground-command.damage", 10.0);
        if (damage <= 0) {
            return;
        }

        // 延迟1tick执行，确保传送完成后再造成伤害
        if (plugin.isFolia()) {
            targetPlayer.getScheduler().runDelayed(plugin, (task) -> {
                if (targetPlayer.isOnline() && !targetPlayer.isDead()) {
                    targetPlayer.damage(damage);
                }
            }, null, 1L);
        } else {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (targetPlayer.isOnline() && !targetPlayer.isDead()) {
                    targetPlayer.damage(damage);
                }
            });
        }
    }


}