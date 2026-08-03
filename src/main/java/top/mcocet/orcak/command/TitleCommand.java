package top.mcocet.orcak.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import top.mcocet.orcak.Orcak;
import top.mcocet.orcak.util.DatabaseManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 称号命令执行器
 * 处理玩家和管理员的称号设置命令
 */
public class TitleCommand implements CommandExecutor, TabCompleter {

    private final Orcak plugin;
    private final DatabaseManager databaseManager;

    public TitleCommand(Orcak plugin, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // 检查称号系统是否启用
        boolean enabled = plugin.getConfigManager().getConfig()
                .getBoolean("title-system.enabled", true);
        if (!enabled) {
            sender.sendMessage("§c称号系统当前已禁用！");
            return true;
        }

        if (args.length == 0) {
            // 无参数时打开GUI选择器
            if (!(sender instanceof Player)) {
                sender.sendMessage("§c此命令只能由玩家执行！");
                return true;
            }
            Player player = (Player) sender;
            plugin.getGuiManager().openTitleSelector(player, player, false);
            return true;
        }

        String subCommand = args[0].toLowerCase();

        switch (subCommand) {
            case "set":
                return handleSet(sender, args);
            case "clear":
                return handleClear(sender, args);
            case "admin":
                return handleAdmin(sender, args);
            case "custom":
                return handleCustom(sender, args);
            case "lock":
                return handleLock(sender, args, true);
            case "unlock":
                return handleLock(sender, args, false);
            case "list":
                return handleList(sender);
            default:
                sendHelp(sender);
                return true;
        }
    }

    /**
     * 处理玩家设置自己的称号
     */
    private boolean handleSet(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家执行！");
            return true;
        }

        Player player = (Player) sender;

        // 检查称号是否被锁定
        if (databaseManager.isPlayerTitleLocked(player.getUniqueId())) {
            player.sendMessage("§c你的称号已被锁定，无法更换！请联系管理员解锁。");
            return true;
        }

        if (args.length < 2) {
            player.sendMessage("§c用法: /ctitle set <称号名称>");
            return true;
        }

        // 获取可用称号列表
        List<String> availableTitles = getAvailableTitles();
        if (availableTitles.isEmpty()) {
            player.sendMessage("§c当前没有可用的称号！");
            return true;
        }

        String titleName = args[1];

        // 检查是否是有效的称号
        String matchedTitle = null;
        for (String title : availableTitles) {
            String plainTitle = stripColorCodes(title);
            if (plainTitle.equalsIgnoreCase(titleName)) {
                matchedTitle = title;
                break;
            }
        }

        if (matchedTitle == null) {
            sender.sendMessage("§c无效的称号名称！请使用 /ctitle list 查看可用称号。");
            return true;
        }

        // 设置称号
        databaseManager.setPlayerTitle(player.getUniqueId(), player.getName(), matchedTitle);
        player.sendMessage("§a你的称号已设置为: " + translateColorCodes(matchedTitle));
        return true;
    }

    /**
     * 处理清除称号
     */
    private boolean handleClear(CommandSender sender, String[] args) {
        if (args.length > 1 && sender.hasPermission("orcak.admin.title")) {
            // 管理员清除其他玩家的称号
            String targetName = args[1];
            Player target = Bukkit.getPlayerExact(targetName);
            if (target != null) {
                databaseManager.setPlayerTitle(target.getUniqueId(), target.getName(), "");
                sender.sendMessage("§a已清除玩家 " + targetName + " 的称号！");
                target.sendMessage("§e管理员已清除你的称号！");
            } else {
                sender.sendMessage("§c玩家 " + targetName + " 不在线！");
            }
            return true;
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家执行！");
            return true;
        }

        Player player = (Player) sender;
        
        // 检查称号是否被锁定
        if (databaseManager.isPlayerTitleLocked(player.getUniqueId())) {
            player.sendMessage("§c你的称号已被锁定，无法清除！请联系管理员解锁。");
            return true;
        }

        databaseManager.setPlayerTitle(player.getUniqueId(), player.getName(), "");
        player.sendMessage("§a你的称号已清除！");
        return true;
    }

    /**
     * 处理管理员命令
     */
    private boolean handleAdmin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.title")) {
            sender.sendMessage("§c你没有权限使用此命令！");
            return true;
        }

        if (args.length < 3) {
            sender.sendMessage("§c用法: /ctitle admin <玩家名> <称号名称>");
            sender.sendMessage("§c用法: /ctitle admin <玩家名> clear");
            return true;
        }

        String targetName = args[1];
        Player target = Bukkit.getPlayerExact(targetName);

        if (target == null) {
            sender.sendMessage("§c玩家 " + targetName + " 不在线！");
            return true;
        }

        String titleAction = args[2];

        if (titleAction.equalsIgnoreCase("clear")) {
            databaseManager.setPlayerTitle(target.getUniqueId(), target.getName(), "");
            sender.sendMessage("§a已清除玩家 " + targetName + " 的称号！");
            target.sendMessage("§e管理员已清除你的称号！");
            return true;
        }

        // 获取所有称号（包括管理员专属）
        List<String> allTitles = getAllTitles();
        String matchedTitle = null;
        for (String title : allTitles) {
            String plainTitle = stripColorCodes(title);
            if (plainTitle.equalsIgnoreCase(titleAction)) {
                matchedTitle = title;
                break;
            }
        }

        if (matchedTitle == null) {
            sender.sendMessage("§c无效的称号名称！请使用 /ctitle list 查看可用称号。");
            return true;
        }

        // 检查是否是管理员专属称号
        List<String> adminTitles = getAdminTitles();
        boolean isAdminTitle = false;
        for (String adminTitle : adminTitles) {
            if (adminTitle.equals(matchedTitle)) {
                isAdminTitle = true;
                break;
            }
        }
        
        databaseManager.setPlayerTitle(target.getUniqueId(), target.getName(), matchedTitle);
        if (isAdminTitle) {
            sender.sendMessage("§a已设置玩家 " + targetName + " 的专属称号为: " + translateColorCodes(matchedTitle));
        } else {
            sender.sendMessage("§a已设置玩家 " + targetName + " 的称号为: " + translateColorCodes(matchedTitle));
        }
        target.sendMessage("§e管理员已设置你的称号为: " + translateColorCodes(matchedTitle));
        return true;
    }

    /**
     * 处理自定义称号（管理员专用，支持颜色代码）
     */
    private boolean handleCustom(CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.title")) {
            sender.sendMessage("§c你没有权限使用此命令！");
            return true;
        }

        if (args.length < 3) {
            sender.sendMessage("§c用法: /ctitle custom <玩家名> <称号内容>");
            sender.sendMessage("§7提示: 称号内容支持颜色代码，如 &c红色&a绿色");
            sender.sendMessage("§7示例: /ctitle custom Steve &c&l[VIP]&r&6土豪");
            return true;
        }

        String targetName = args[1];
        Player target = Bukkit.getPlayerExact(targetName);

        if (target == null) {
            sender.sendMessage("§c玩家 " + targetName + " 不在线！");
            return true;
        }

        // 拼接称号内容（支持空格）
        StringBuilder titleBuilder = new StringBuilder();
        for (int i = 2; i < args.length; i++) {
            if (i > 2) titleBuilder.append(" ");
            titleBuilder.append(args[i]);
        }
        String customTitle = titleBuilder.toString();

        // 验证称号长度（去除颜色代码后）
        String plainTitle = stripColorCodes(customTitle);
        if (plainTitle.isEmpty()) {
            sender.sendMessage("§c称号内容不能为空！");
            return true;
        }
        if (plainTitle.length() > 20) {
            sender.sendMessage("§c称号内容过长！最多20个字符（不含颜色代码）。");
            return true;
        }

        // 设置自定义称号
        databaseManager.setPlayerTitle(target.getUniqueId(), target.getName(), customTitle);
        sender.sendMessage("§a已设置玩家 " + targetName + " 的自定义称号为: " + translateColorCodes(customTitle));
        target.sendMessage("§e管理员已设置你的称号为: " + translateColorCodes(customTitle));
        return true;
    }

    /**
     * 处理称号锁定/解锁
     * @param lock true=锁定, false=解锁
     */
    private boolean handleLock(CommandSender sender, String[] args, boolean lock) {
        if (!sender.hasPermission("orcak.admin.title")) {
            sender.sendMessage("§c你没有权限使用此命令！");
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /ctitle " + (lock ? "lock" : "unlock") + " <玩家名>");
            return true;
        }

        String targetName = args[1];
        Player target = Bukkit.getPlayerExact(targetName);

        if (target == null) {
            sender.sendMessage("§c玩家 " + targetName + " 不在线！");
            return true;
        }

        if (lock) {
            databaseManager.lockPlayerTitle(target.getUniqueId(), target.getName());
            sender.sendMessage("§a已锁定玩家 " + targetName + " 的称号！");
            target.sendMessage("§e管理员已锁定你的称号，你现在无法更换称号。");
        } else {
            databaseManager.unlockPlayerTitle(target.getUniqueId(), target.getName());
            sender.sendMessage("§a已解锁玩家 " + targetName + " 的称号！");
            target.sendMessage("§e管理员已解锁你的称号，你现在可以更换称号了。");
        }
        return true;
    }

    /**
     * 处理列出可用称号
     */
    private boolean handleList(CommandSender sender) {
        List<String> titles = getAvailableTitles();
        List<String> adminTitles = getAdminTitles();

        if (titles.isEmpty() && adminTitles.isEmpty()) {
            sender.sendMessage("§c当前没有配置任何称号！");
            return true;
        }

        sender.sendMessage("§6========== 可用称号列表 ==========");
        
        // 显示普通称号
        if (!titles.isEmpty()) {
            sender.sendMessage("§b§l普通称号:");
            for (int i = 0; i < titles.size(); i++) {
                String title = titles.get(i);
                sender.sendMessage("  §e" + (i + 1) + ". §r" + translateColorCodes(title) + " §7(" + stripColorCodes(title) + ")");
            }
        }
        
        // 显示管理员专属称号（仅管理员可见）
        if (sender.hasPermission("orcak.admin.title") && !adminTitles.isEmpty()) {
            sender.sendMessage("");
            sender.sendMessage("§c§l管理员专属称号:");
            for (int i = 0; i < adminTitles.size(); i++) {
                String title = adminTitles.get(i);
                sender.sendMessage("  §e" + (i + 1) + ". §r" + translateColorCodes(title) + " §7(" + stripColorCodes(title) + ")");
            }
        }
        
        sender.sendMessage("§6================================");
        sender.sendMessage("§7使用 §f/ctitle set <称号名称> §7来设置你的称号");
        if (sender.hasPermission("orcak.admin.title")) {
            sender.sendMessage("§7使用 §f/ctitle admin <玩家> <称号名称> §7为玩家设置专属称号");
        }
        return true;
    }

    /**
     * 发送帮助信息
     */
    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§6========== 称号系统帮助 ==========");
        sender.sendMessage("§e/ctitle set <称号名称> §7- 设置你的称号");
        sender.sendMessage("§e/ctitle clear §7- 清除你的称号");
        sender.sendMessage("§e/ctitle list §7- 查看可用称号列表");
        if (sender.hasPermission("orcak.admin.title")) {
            sender.sendMessage("§e/ctitle admin <玩家名> <称号名称> §7- 为指定玩家设置预设称号");
            sender.sendMessage("§e/ctitle custom <玩家名> <称号内容> §7- 为指定玩家设置自定义称号");
            sender.sendMessage("§7  支持颜色代码，如: &c红色 &a绿色 &l加粗");
            sender.sendMessage("§e/ctitle lock <玩家名> §7- 锁定玩家称号（禁止更换）");
            sender.sendMessage("§e/ctitle unlock <玩家名> §7- 解锁玩家称号");
            sender.sendMessage("§e/ctitle admin <玩家名> clear §7- 清除指定玩家的称号");
            sender.sendMessage("§e/ctitle clear <玩家名> §7- 清除指定玩家的称号");
        }
        sender.sendMessage("§6==================================");
    }

    /**
     * 从配置中获取普通称号列表
     */
    private List<String> getAvailableTitles() {
        return plugin.getConfigManager().getConfig().getStringList("title-system.titles");
    }

    /**
     * 从配置中获取管理员专属称号列表
     */
    private List<String> getAdminTitles() {
        return plugin.getConfigManager().getConfig().getStringList("title-system.admin-titles");
    }

    /**
     * 获取所有称号（普通 + 管理员）
     */
    private List<String> getAllTitles() {
        List<String> all = new ArrayList<>();
        all.addAll(getAvailableTitles());
        all.addAll(getAdminTitles());
        return all;
    }

    /**
     * 转换颜色代码 (& -> §)
     */
    private String translateColorCodes(String text) {
        if (text == null) return "";
        return text.replace('&', '§');
    }

    /**
     * 去除颜色代码
     */
    private String stripColorCodes(String text) {
        if (text == null) return "";
        return text.replaceAll("&[0-9a-fA-Fk-oK-OrR]", "").replaceAll("§[0-9a-fA-Fk-oK-OrR]", "");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            completions.addAll(Arrays.asList("set", "clear", "list"));
            if (sender.hasPermission("orcak.admin.title")) {
                completions.add("admin");
                completions.add("custom");
                completions.add("lock");
                completions.add("unlock");
            }
        } else if (args.length == 2) {
            String subCommand = args[0].toLowerCase();
            if (subCommand.equals("set")) {
                // 返回可用称号的纯文本名称
                for (String title : getAvailableTitles()) {
                    completions.add(stripColorCodes(title));
                }
            } else if (subCommand.equals("admin") || subCommand.equals("clear") || subCommand.equals("custom") || subCommand.equals("lock") || subCommand.equals("unlock")) {
                // 返回在线玩家列表
                completions.addAll(Bukkit.getOnlinePlayers().stream()
                        .map(Player::getName)
                        .collect(Collectors.toList()));
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("admin")) {
            // 返回所有称号（包括管理员专属）或 clear
            completions.add("clear");
            for (String title : getAllTitles()) {
                completions.add(stripColorCodes(title));
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("custom")) {
            // 自定义称号提供一些示例
            completions.add("&c&l[VIP]&r");
            completions.add("&6&l[土豪]&r");
            completions.add("&b&l[大佬]&r");
            completions.add("&a&l[萌新]&r");
            completions.add("&d&l[女神]&r");
            completions.add("&e&l[男神]&r");
        }

        return completions.stream()
                .filter(s -> s.toLowerCase().startsWith(args[args.length - 1].toLowerCase()))
                .collect(Collectors.toList());
    }
}
