package top.mcocet.orcak.gui;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import top.mcocet.orcak.Orcak;
import top.mcocet.orcak.util.DatabaseManager;
import top.mcocet.orcak.util.PlayerStats;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Orcak 插件主GUI管理器
 * 提供所有功能的图形化界面
 */
public class OrcakGuiManager {

    private final Orcak plugin;
    private final DatabaseManager databaseManager;

    public OrcakGuiManager(Orcak plugin, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
    }

    /**
     * 打开主面板
     */
    public void openMainPanel(Player player) {
        // 权限检查：只有管理员才能打开管理面板
        if (!player.hasPermission("orcak.admin")) {
            player.sendMessage("§c你没有权限打开管理面板！");
            return;
        }
        SimpleMenu menu = new SimpleMenu("§6§lOrcak 管理面板", 5);

        // 边框
        SimpleMenuItem border = new SimpleMenuItem(Material.BLACK_STAINED_GLASS_PANE, " ");
        menu.fillBorder(border);

        // 玩家管理
        menu.setItem(1, 1, new SimpleMenuItem(Material.PLAYER_HEAD, "§e§l玩家管理",
                "§7查看和管理在线玩家",
                "§7包含：信息查看、数据同步、禁言等",
                "",
                "§e点击打开").onClick(e -> openPlayerManager(player)));

        // 游戏模式锁定
        menu.setItem(1, 3, new SimpleMenuItem(Material.DIAMOND_SWORD, "§b§l游戏模式管理",
                "§7锁定/解锁玩家游戏模式",
                "§7强制玩家保持指定游戏模式",
                "",
                "§e点击打开").onClick(e -> openGameModeManager(player)));

        // 位置锁定
        menu.setItem(1, 5, new SimpleMenuItem(Material.ENDER_PEARL, "§a§l位置锁定",
                "§7锁定/解锁玩家位置",
                "§7防止玩家移动",
                "",
                "§e点击打开").onClick(e -> openPositionManager(player)));

        // 聊天管理
        menu.setItem(1, 7, new SimpleMenuItem(Material.OAK_SIGN, "§d§l聊天管理",
                "§7管理聊天相关功能",
                "§7包含：禁言、全员禁言、颜色设置",
                "",
                "§e点击打开").onClick(e -> openChatManager(player)));

        // 违禁物品
        menu.setItem(3, 1, new SimpleMenuItem(Material.BARRIER, "§c§l违禁物品",
                "§7管理违禁物品列表",
                "§7添加/移除/查看违禁物品",
                "",
                "§e点击打开").onClick(e -> openBannedItemsManager(player)));

        // 统计信息
        menu.setItem(3, 3, new SimpleMenuItem(Material.BOOK, "§6§l统计信息",
                "§7查看玩家统计数据",
                "§7游戏时长、击杀、死亡等",
                "",
                "§e点击打开").onClick(e -> openStatsPanel(player)));

        // 称号设置
        menu.setItem(3, 5, new SimpleMenuItem(Material.NAME_TAG, "§e§l称号设置",
                "§7设置你的称号",
                "§7在聊天中展示个性称号",
                "",
                "§e点击打开").onClick(e -> openTitleSelector(player, player, false)));

        // 配置管理
        menu.setItem(3, 7, new SimpleMenuItem(Material.CHEST, "§7§l配置管理",
                "§7重载插件配置",
                "",
                "§e点击重载").onClick(e -> {
            player.performCommand("orcak reload");
            player.closeInventory();
        }));

        // 关闭按钮
        menu.setItem(4, 4, new SimpleMenuItem(Material.BARRIER, "§c§l关闭",
                "§7关闭此菜单").onClick(e -> player.closeInventory()));

        menu.open(player);
    }

    /**
     * 打开玩家管理面板
     */
    public void openPlayerManager(Player viewer) {
        // 权限检查
        if (!viewer.hasPermission("orcak.admin")) {
            viewer.sendMessage("§c你没有权限打开此面板！");
            return;
        }
        SimpleMenu menu = new SimpleMenu("§e§l玩家管理", 6);
        SimpleMenuItem border = new SimpleMenuItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        menu.fillBorder(border);

        int slot = 10;
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (slot >= 44) break;

            PlayerStats stats = databaseManager.getPlayerStats(target.getUniqueId());
            boolean isMuted = stats != null && stats.isMuted();
            boolean isPosLocked = plugin.isPlayerPositionLocked(target);
            GameMode lockedMode = getLockedMode(target);

            List<String> lore = new ArrayList<>();
            lore.add("§7游戏模式: §f" + target.getGameMode().name());
            lore.add("§7位置锁定: " + (isPosLocked ? "§a是" : "§c否"));
            lore.add("§7禁言状态: " + (isMuted ? "§c已禁言" : "§a正常"));
            if (lockedMode != null) {
                lore.add("§7锁定模式: §f" + lockedMode.name());
            }
            PlayerStats titleStats = databaseManager.getPlayerStats(target.getUniqueId());
            String title = titleStats != null ? titleStats.getTitle() : "";
            lore.add("§7称号: " + (title.isEmpty() ? "§7无" : translateColorCodes(title)));
            lore.add("");
            lore.add("§e左键 §7- 查看详细信息");
            lore.add("§e右键 §7- 禁言/解除禁言");
            lore.add("§e中键 §7- 设置称号");
            lore.add("§eShift+左键 §7- 锁定游戏模式");
            lore.add("§eShift+右键 §7- 锁定位置");

            Material headMaterial = isMuted ? Material.RED_WOOL : Material.PLAYER_HEAD;
            menu.setItem(slot, new SimpleMenuItem(headMaterial, "§f" + target.getName(), lore)
                    .onClick(e -> handlePlayerClick(e, viewer, target)));

            slot++;
            if ((slot % 9) == 8) slot += 2;
        }

        // 返回按钮
        menu.setItem(5, 0, new SimpleMenuItem(Material.ARROW, "§7返回主面板")
                .onClick(e -> openMainPanel(viewer)));

        menu.open(viewer);
    }

    /**
     * 打开游戏模式管理面板
     */
    public void openGameModeManager(Player player) {
        // 权限检查
        if (!player.hasPermission("orcak.admin")) {
            player.sendMessage("§c你没有权限打开此面板！");
            return;
        }
        SimpleMenu menu = new SimpleMenu("§b§l游戏模式管理", 5);
        SimpleMenuItem border = new SimpleMenuItem(Material.BLUE_STAINED_GLASS_PANE, " ");
        menu.fillBorder(border);

        int slot = 10;
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (slot >= 35) break;

            GameMode lockedMode = getLockedMode(target);
            boolean isLocked = lockedMode != null;

            List<String> lore = new ArrayList<>();
            lore.add("§7当前模式: §f" + target.getGameMode().name());
            lore.add("§7锁定状态: " + (isLocked ? "§a锁定为 " + lockedMode.name() : "§c未锁定"));
            lore.add("");
            if (isLocked) {
                lore.add("§e点击 §7- 解锁游戏模式");
            } else {
                lore.add("§e点击 §7- 锁定为当前模式");
            }

            Material icon = isLocked ? Material.GREEN_WOOL : Material.RED_WOOL;
            menu.setItem(slot, new SimpleMenuItem(icon, "§f" + target.getName(), lore)
                    .onClick(e -> {
                        if (isLocked) {
                            player.performCommand("orcak gamemode unlock " + target.getName());
                        } else {
                            player.performCommand("orcak gamemode lock " + target.getName() + " " + target.getGameMode().name().toLowerCase());
                        }
                        openGameModeManager(player);
                    }));

            slot++;
            if ((slot % 9) == 8) slot += 2;
        }

        menu.setItem(4, 0, new SimpleMenuItem(Material.ARROW, "§7返回主面板")
                .onClick(e -> openMainPanel(player)));

        menu.open(player);
    }

    /**
     * 打开位置锁定管理面板
     */
    public void openPositionManager(Player player) {
        // 权限检查
        if (!player.hasPermission("orcak.admin")) {
            player.sendMessage("§c你没有权限打开此面板！");
            return;
        }
        SimpleMenu menu = new SimpleMenu("§a§l位置锁定管理", 5);
        SimpleMenuItem border = new SimpleMenuItem(Material.LIME_STAINED_GLASS_PANE, " ");
        menu.fillBorder(border);

        int slot = 10;
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (slot >= 35) break;

            boolean isLocked = plugin.isPlayerPositionLocked(target);

            List<String> lore = new ArrayList<>();
            lore.add("§7位置: §f" + formatLocation(target.getLocation()));
            lore.add("§7锁定状态: " + (isLocked ? "§a已锁定" : "§c未锁定"));
            lore.add("");
            if (isLocked) {
                lore.add("§e点击 §7- 解锁位置");
            } else {
                lore.add("§e点击 §7- 锁定到当前位置");
            }

            Material icon = isLocked ? Material.GREEN_WOOL : Material.RED_WOOL;
            menu.setItem(slot, new SimpleMenuItem(icon, "§f" + target.getName(), lore)
                    .onClick(e -> {
                        if (isLocked) {
                            player.performCommand("orcak unlockpos " + target.getName());
                        } else {
                            player.performCommand("orcak lockpos " + target.getName());
                        }
                        openPositionManager(player);
                    }));

            slot++;
            if ((slot % 9) == 8) slot += 2;
        }

        menu.setItem(4, 0, new SimpleMenuItem(Material.ARROW, "§7返回主面板")
                .onClick(e -> openMainPanel(player)));

        menu.open(player);
    }

    /**
     * 打开聊天管理面板
     */
    public void openChatManager(Player player) {
        // 权限检查
        if (!player.hasPermission("orcak.admin")) {
            player.sendMessage("§c你没有权限打开此面板！");
            return;
        }
        SimpleMenu menu = new SimpleMenu("§d§l聊天管理", 4);
        SimpleMenuItem border = new SimpleMenuItem(Material.PURPLE_STAINED_GLASS_PANE, " ");
        menu.fillBorder(border);

        boolean isGlobalMuted = plugin.isGlobalMuted();

        // 全员禁言
        menu.setItem(1, 2, new SimpleMenuItem(isGlobalMuted ? Material.REDSTONE_BLOCK : Material.EMERALD_BLOCK,
                isGlobalMuted ? "§c§l关闭全员禁言" : "§a§l开启全员禁言",
                "§7当前状态: " + (isGlobalMuted ? "§c开启" : "§a关闭"),
                "",
                "§e点击切换").onClick(e -> {
            player.performCommand("orcak muteall");
            openChatManager(player);
        }));

        // 设置聊天颜色
        menu.setItem(1, 4, new SimpleMenuItem(Material.PAINTING, "§e§l设置聊天颜色",
                "§7设置自己的聊天颜色",
                "",
                "§e点击打开").onClick(e -> {
            player.sendMessage("§e请使用指令: /chatcolor <名字颜色> [消息颜色]");
            player.closeInventory();
        }));

        // 禁言玩家列表
        menu.setItem(1, 6, new SimpleMenuItem(Material.BOOK, "§c§l禁言管理",
                "§7管理被禁言的玩家",
                "",
                "§e点击打开").onClick(e -> openMutedPlayersManager(player)));

        menu.setItem(3, 4, new SimpleMenuItem(Material.ARROW, "§7返回主面板")
                .onClick(e -> openMainPanel(player)));

        menu.open(player);
    }

    /**
     * 打开禁言玩家管理面板
     */
    public void openMutedPlayersManager(Player player) {
        // 权限检查
        if (!player.hasPermission("orcak.admin")) {
            player.sendMessage("§c你没有权限打开此面板！");
            return;
        }
        SimpleMenu menu = new SimpleMenu("§c§l禁言管理", 5);
        SimpleMenuItem border = new SimpleMenuItem(Material.RED_STAINED_GLASS_PANE, " ");
        menu.fillBorder(border);

        int slot = 10;
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (slot >= 35) break;

            PlayerStats stats = databaseManager.getPlayerStats(target.getUniqueId());
            boolean isMuted = stats != null && stats.isMuted();

            List<String> lore = new ArrayList<>();
            lore.add("§7禁言状态: " + (isMuted ? "§c已禁言" : "§a正常"));
            lore.add("");
            if (isMuted) {
                lore.add("§e点击 §7- 解除禁言");
            } else {
                lore.add("§e点击 §7- 禁言玩家");
            }

            Material icon = isMuted ? Material.RED_WOOL : Material.GREEN_WOOL;
            menu.setItem(slot, new SimpleMenuItem(icon, "§f" + target.getName(), lore)
                    .onClick(e -> {
                        if (isMuted) {
                            player.performCommand("orcak unmute " + target.getName());
                        } else {
                            player.performCommand("orcak mute " + target.getName());
                        }
                        openMutedPlayersManager(player);
                    }));

            slot++;
            if ((slot % 9) == 8) slot += 2;
        }

        menu.setItem(4, 0, new SimpleMenuItem(Material.ARROW, "§7返回")
                .onClick(e -> openChatManager(player)));

        menu.open(player);
    }

    /**
     * 打开违禁物品管理面板
     */
    public void openBannedItemsManager(Player player) {
        // 权限检查
        if (!player.hasPermission("orcak.admin")) {
            player.sendMessage("§c你没有权限打开此面板！");
            return;
        }
        SimpleMenu menu = new SimpleMenu("§c§l违禁物品管理", 4);
        SimpleMenuItem border = new SimpleMenuItem(Material.RED_STAINED_GLASS_PANE, " ");
        menu.fillBorder(border);

        // 添加手中物品
        menu.setItem(1, 2, new SimpleMenuItem(Material.DIAMOND, "§a§l添加手中物品",
                "§7将当前手持物品添加到违禁列表",
                "",
                "§e点击添加").onClick(e -> {
            player.performCommand("orcak addbanned");
            openBannedItemsManager(player);
        }));

        // 查看列表
        menu.setItem(1, 4, new SimpleMenuItem(Material.BOOK, "§e§l查看列表",
                "§7查看所有违禁物品",
                "",
                "§e点击查看").onClick(e -> {
            player.performCommand("orcak listbanned");
            player.closeInventory();
        }));

        // 移除物品
        menu.setItem(1, 6, new SimpleMenuItem(Material.BARRIER, "§c§l移除物品",
                "§7移除违禁物品",
                "§7请使用指令: /orcak removebanned <索引>",
                "",
                "§e点击关闭并提示指令").onClick(e -> {
            player.sendMessage("§e请使用指令: /orcak removebanned <索引>");
            player.closeInventory();
        }));

        menu.setItem(3, 4, new SimpleMenuItem(Material.ARROW, "§7返回主面板")
                .onClick(e -> openMainPanel(player)));

        menu.open(player);
    }

    /**
     * 打开统计信息面板
     */
    public void openStatsPanel(Player player) {
        // 权限检查
        if (!player.hasPermission("orcak.admin")) {
            player.sendMessage("§c你没有权限打开此面板！");
            return;
        }
        SimpleMenu menu = new SimpleMenu("§6§l统计信息", 5);
        SimpleMenuItem border = new SimpleMenuItem(Material.YELLOW_STAINED_GLASS_PANE, " ");
        menu.fillBorder(border);

        int slot = 10;
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (slot >= 35) break;

            PlayerStats stats = databaseManager.getPlayerStats(target.getUniqueId());
            if (stats == null) continue;

            long playTime = stats.getPlayTime();
            long hours = playTime / 3600;
            long minutes = (playTime % 3600) / 60;

            List<String> lore = new ArrayList<>();
            lore.add("§7游戏时长: §f" + hours + "小时 " + minutes + "分钟");
            lore.add("§7击杀: §f" + stats.getKills());
            lore.add("§7死亡: §f" + stats.getDeaths());
            lore.add("§7K/D: §f" + String.format("%.2f", stats.getDeaths() > 0 ? (double) stats.getKills() / stats.getDeaths() : stats.getKills()));
            lore.add("");
            lore.add("§e点击 §7- 查看详细统计");

            menu.setItem(slot, new SimpleMenuItem(Material.PLAYER_HEAD, "§f" + target.getName(), lore)
                    .onClick(e -> {
                        player.performCommand("stat " + target.getName());
                        player.closeInventory();
                    }));

            slot++;
            if ((slot % 9) == 8) slot += 2;
        }

        menu.setItem(4, 0, new SimpleMenuItem(Material.ARROW, "§7返回主面板")
                .onClick(e -> openMainPanel(player)));

        menu.open(player);
    }

    /**
     * 打开称号选择器
     * @param viewer 查看者
     * @param target 目标玩家（为谁设置称号）
     * @param adminMode 是否为管理员模式（可以为他人设置）
     */
    public void openTitleSelector(Player viewer, Player target, boolean adminMode) {
        openTitleSelector(viewer, target, adminMode, 0);
    }
    
    /**
     * 打开称号选择器（带翻页）
     * @param viewer 查看者
     * @param target 目标玩家
     * @param adminMode 是否为管理员模式
     * @param page 当前页码（从0开始）
     */
    public void openTitleSelector(Player viewer, Player target, boolean adminMode, int page) {
        List<String> titles = plugin.getConfigManager().getConfig().getStringList("title-system.titles");
        List<String> adminTitles = plugin.getConfigManager().getConfig().getStringList("title-system.admin-titles");
        
        // 如果是管理员模式，合并普通称号和管理员称号
        List<String> allTitles = new ArrayList<>(titles);
        if (adminMode && viewer.hasPermission("orcak.admin.title")) {
            allTitles.addAll(adminTitles);
        }
        
        if (allTitles.isEmpty()) {
            viewer.sendMessage("§c当前没有可用的称号！");
            viewer.closeInventory();
            return;
        }
        
        // 固定6行，底部作为控制栏
        int rows = 6;
        SimpleMenu menu = new SimpleMenu("§e§l称号选择器 §7(第" + (page + 1) + "页)", rows);
        SimpleMenuItem border = new SimpleMenuItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        menu.fillBorder(border);
        
        // 获取当前称号
        PlayerStats stats = databaseManager.getPlayerStats(target.getUniqueId());
        String currentTitle = stats != null ? stats.getTitle() : "";
        boolean isTitleLocked = stats != null && stats.isTitleLocked();
        
        // 标题/控制栏占用首尾行，内容安全区为第3~5行中间7列，共21个
        int itemsPerPage = 21;
        int totalPages = (allTitles.size() - 1) / itemsPerPage + 1;
        
        // 确保页码有效
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        
        final int currentPage = page;
        
        // 添加清除称号按钮（第2行第2列）
        menu.setItem(1, 1, new SimpleMenuItem(Material.BARRIER, "§c§l清除称号",
                "§7点击清除当前称号",
                isTitleLocked ? "§c§l称号已锁定，无法清除" : "",
                isTitleLocked ? "§c无法操作" : "§e点击清除").onClick(e -> {
            if (!adminMode && isTitleLocked) {
                viewer.sendMessage("§c你的称号已被锁定，无法清除！");
                return;
            }
            try {
                databaseManager.setPlayerTitle(target.getUniqueId(), target.getName(), "");
            } catch (RuntimeException exception) {
                viewer.sendMessage("§c清除称号失败，请查看控制台日志。");
                plugin.getLogger().severe("清除玩家称号失败: " + target.getName() + " - " + exception.getMessage());
                return;
            }
            if (adminMode && !viewer.equals(target)) {
                viewer.sendMessage("§a已清除玩家 " + target.getName() + " 的称号！");
                target.sendMessage("§e管理员已清除你的称号！");
            } else {
                viewer.sendMessage("§a你的称号已清除！");
            }
            viewer.closeInventory();
        }));
        
        // 显示当前称号（第2行第5列）
        String displayCurrent = currentTitle.isEmpty() ? "§7无" : translateColorCodes(currentTitle);
        List<String> currentTitleLore = new ArrayList<>();
        currentTitleLore.add("§7" + displayCurrent);
        if (isTitleLocked) {
            currentTitleLore.add("§c§l称号已锁定");
            currentTitleLore.add("§7锁定后无法自行更换称号");
        }
        if (adminMode) {
            currentTitleLore.add("");
            currentTitleLore.add("§7目标玩家: §f" + target.getName());
        }
        menu.setItem(1, 4, new SimpleMenuItem(Material.NAME_TAG, "§6§l当前称号", currentTitleLore));
        
        // 返回按钮（第2行第8列）
        if (adminMode) {
            menu.setItem(1, 7, new SimpleMenuItem(Material.ARROW, "§7返回",
                    "§7点击返回玩家管理").onClick(e -> openPlayerManager(viewer)));
        } else {
            // 普通玩家模式：显示关闭按钮而不是返回按钮
            menu.setItem(1, 7, new SimpleMenuItem(Material.BARRIER, "§c§l关闭",
                    "§7点击关闭面板").onClick(e -> viewer.closeInventory()));
        }
        
        // 添加称号选项
        int startIndex = currentPage * itemsPerPage;
        int endIndex = Math.min(startIndex + itemsPerPage, allTitles.size());
        int slot = 19; // 从第3行开始
        
        for (int i = startIndex; i < endIndex; i++) {
            String title = allTitles.get(i);
            
            String plainTitle = stripColorCodes(title);
            boolean isSelected = title.equals(currentTitle);
            boolean isAdminTitle = adminTitles.contains(title);
            
            List<String> lore = new ArrayList<>();
            lore.add("§7预览: " + translateColorCodes(title));
            if (isAdminTitle) {
                lore.add("§c§l管理员专属");
            }
            if (isSelected) {
                lore.add("§a§l当前已佩戴");
            }
            lore.add("");
            lore.add(isSelected ? "§e点击重新选择" : "§e点击佩戴");
            
            Material icon = isSelected ? Material.ENCHANTED_BOOK : (isAdminTitle ? Material.WRITTEN_BOOK : Material.BOOK);
            String name = (isSelected ? "§a§l" : "§f") + plainTitle + (isAdminTitle ? " §c[专属]" : "");
            
            menu.setItem(slot, new SimpleMenuItem(icon, name, lore)
                    .onClick(e -> {
                        // 检查称号是否被锁定（非管理员模式）
                        if (!adminMode && isTitleLocked) {
                            viewer.sendMessage("§c你的称号已被锁定，无法更换！请联系管理员解锁。");
                            return;
                        }
                        try {
                            databaseManager.setPlayerTitle(target.getUniqueId(), target.getName(), title);
                        } catch (RuntimeException exception) {
                            viewer.sendMessage("§c设置称号失败，请查看控制台日志。");
                            plugin.getLogger().severe("设置玩家称号失败: " + target.getName() + " - " + exception.getMessage());
                            return;
                        }
                        if (adminMode && !viewer.equals(target)) {
                            if (isAdminTitle) {
                                viewer.sendMessage("§a已设置玩家 " + target.getName() + " 的专属称号为: " + translateColorCodes(title));
                            } else {
                                viewer.sendMessage("§a已设置玩家 " + target.getName() + " 的称号为: " + translateColorCodes(title));
                            }
                            target.sendMessage("§e管理员已设置你的称号为: " + translateColorCodes(title));
                        } else {
                            viewer.sendMessage("§a你的称号已设置为: " + translateColorCodes(title));
                        }
                        // 刷新界面
                        openTitleSelector(viewer, target, adminMode, currentPage);
                    }));
            
            slot++;
            // 跳过边框列
            if ((slot % 9) == 8) slot += 2;
        }
        
        // 底部控制栏 - 上一页按钮
        if (currentPage > 0) {
            menu.setItem(5, 1, new SimpleMenuItem(Material.ARROW, "§e§l上一页",
                    "§7点击切换到上一页",
                    "§7当前: 第" + (currentPage + 1) + "/" + totalPages + "页").onClick(e -> {
                openTitleSelector(viewer, target, adminMode, currentPage - 1);
            }));
        }
        
        // 底部控制栏 - 页码显示
        menu.setItem(5, 4, new SimpleMenuItem(Material.PAPER, "§6§l页码信息",
                "§7当前页: §e" + (currentPage + 1),
                "§7总页数: §e" + totalPages,
                "§7称号总数: §e" + allTitles.size()));
        
        // 底部控制栏 - 下一页按钮
        if (currentPage < totalPages - 1) {
            menu.setItem(5, 7, new SimpleMenuItem(Material.ARROW, "§e§l下一页",
                    "§7点击切换到下一页",
                    "§7当前: 第" + (currentPage + 1) + "/" + totalPages + "页").onClick(e -> {
                openTitleSelector(viewer, target, adminMode, currentPage + 1);
            }));
        }
        
        menu.open(viewer);
    }

    /**
     * 处理玩家管理面板的点击事件
     */
    private void handlePlayerClick(InventoryClickEvent event, Player viewer, Player target) {
        if (event.isShiftClick() && event.isLeftClick()) {
            // Shift+左键 - 锁定游戏模式
            viewer.performCommand("orcak gamemode lock " + target.getName() + " " + target.getGameMode().name().toLowerCase());
            openPlayerManager(viewer);
        } else if (event.isShiftClick() && event.isRightClick()) {
            // Shift+右键 - 锁定位置
            viewer.performCommand("orcak lockpos " + target.getName());
            openPlayerManager(viewer);
        } else if (event.isRightClick()) {
            // 右键 - 禁言/解除禁言
            PlayerStats stats = databaseManager.getPlayerStats(target.getUniqueId());
            if (stats != null && stats.isMuted()) {
                viewer.performCommand("orcak unmute " + target.getName());
            } else {
                viewer.performCommand("orcak mute " + target.getName());
            }
            openPlayerManager(viewer);
        } else if (event.getClick().isCreativeAction()) {
            // 中键 - 设置称号
            openTitleSelector(viewer, target, true);
        } else {
            // 左键 - 查看信息
            viewer.performCommand("orcak info " + target.getName());
            viewer.closeInventory();
        }
    }

    /**
     * 获取玩家锁定的游戏模式
     */
    private GameMode getLockedMode(Player player) {
        try {
            Class<?> listenerClass = Class.forName("top.mcocet.orcak.listener.GameModeLockListener");
            java.lang.reflect.Method method = listenerClass.getMethod("getLockedMode", Player.class);
            return (GameMode) method.invoke(null, player);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 格式化位置信息
     */
    private String formatLocation(org.bukkit.Location loc) {
        return String.format("%.1f, %.1f, %.1f [%s]", loc.getX(), loc.getY(), loc.getZ(), loc.getWorld().getName());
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
}
