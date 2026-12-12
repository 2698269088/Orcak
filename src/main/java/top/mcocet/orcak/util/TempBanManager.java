package top.mcocet.orcak.util;

import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 临时封禁投票管理器
 * 使用原版 /ban 机制实现封禁
 */
public class TempBanManager {

    private final JavaPlugin plugin;

    // 存储活跃投票: 目标玩家UUID -> 投票信息
    private final Map<UUID, VoteSession> activeVotes = new ConcurrentHashMap<>();

    // 记录本插件封禁的玩家（用于区分原版ban和投票ban）: 玩家UUID -> 封禁到期时间
    private final Map<UUID, Long> pluginBannedPlayers = new ConcurrentHashMap<>();

    // 玩家发起投票的冷却时间记录: 玩家UUID -> 上次发起时间
    private final Map<UUID, Long> playerCooldowns = new ConcurrentHashMap<>();

    // 目标玩家被投票的冷却时间记录: 玩家UUID -> 上次被投票时间
    private final Map<UUID, Long> targetCooldowns = new ConcurrentHashMap<>();

    // 定时任务引用
    private Object voteCheckTask;
    private Object unbanCheckTask;

    public TempBanManager(JavaPlugin plugin) {
        this.plugin = plugin;
        startVoteChecker();
        startUnbanChecker();
    }

    /**
     * 启动投票检查定时任务
     */
    private void startVoteChecker() {
        long interval = 20L * 30; // 每30秒检查一次

        if (isFolia()) {
            voteCheckTask = Bukkit.getGlobalRegionScheduler().runAtFixedRate(
                plugin,
                (task) -> checkExpiredVotes(),
                interval,
                interval
            );
        } else {
            voteCheckTask = Bukkit.getScheduler().runTaskTimer(
                plugin,
                this::checkExpiredVotes,
                interval,
                interval
            );
        }
    }

    /**
     * 启动自动解封检查定时任务
     */
    private void startUnbanChecker() {
        long interval = 20L * 60; // 每60秒检查一次

        if (isFolia()) {
            unbanCheckTask = Bukkit.getGlobalRegionScheduler().runAtFixedRate(
                plugin,
                (task) -> checkExpiredBans(),
                interval,
                interval
            );
        } else {
            unbanCheckTask = Bukkit.getScheduler().runTaskTimer(
                plugin,
                this::checkExpiredBans,
                interval,
                interval
            );
        }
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
     * 检查过期的投票
     */
    private void checkExpiredVotes() {
        long now = System.currentTimeMillis();
        FileConfiguration config = plugin.getConfig();
        int voteDurationMinutes = config.getInt("temp-ban-vote.vote-duration-minutes", 5);
        long voteDurationMs = voteDurationMinutes * 60L * 1000L;

        List<UUID> expiredVotes = new ArrayList<>();

        for (Map.Entry<UUID, VoteSession> entry : activeVotes.entrySet()) {
            if (now - entry.getValue().getStartTime() > voteDurationMs) {
                expiredVotes.add(entry.getKey());
            }
        }

        for (UUID targetUUID : expiredVotes) {
            endVote(targetUUID, false);
        }
    }

    /**
     * 检查过期的封禁并自动解封
     */
    private void checkExpiredBans() {
        long now = System.currentTimeMillis();
        List<UUID> toUnban = new ArrayList<>();

        for (Map.Entry<UUID, Long> entry : pluginBannedPlayers.entrySet()) {
            if (now >= entry.getValue()) {
                toUnban.add(entry.getKey());
            }
        }

        for (UUID uuid : toUnban) {
            pluginBannedPlayers.remove(uuid);
            // 使用原版 pardon 解封
            OfflinePlayer player = Bukkit.getOfflinePlayer(uuid);
            if (player.getName() != null) {
                Bukkit.getBanList(BanList.Type.NAME).pardon(player.getName());
                plugin.getLogger().info("[TempBanVote] 玩家 " + player.getName() + " 的临时封禁已到期，自动解封。");
            }
        }
    }

    /**
     * 发起投票
     *
     * @param initiator 发起者
     * @param targetName 目标玩家名
     * @param reason 封禁理由
     * @return 发起结果消息，null表示成功
     */
    public String startVote(Player initiator, String targetName, String reason) {
        FileConfiguration config = plugin.getConfig();

        // 检查功能是否启用
        if (!config.getBoolean("temp-ban-vote.enabled", true)) {
            return "§c临时封禁投票功能未启用。";
        }

        // 查找目标玩家
        Player target = Bukkit.getPlayer(targetName);
        if (target == null || !target.isOnline()) {
            OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(targetName);
            if (!offlinePlayer.hasPlayedBefore()) {
                return "§c未找到玩家: " + targetName;
            }
            return "§c玩家 " + targetName + " 不在线，只能对在线玩家发起投票。";
        }

        UUID targetUUID = target.getUniqueId();
        UUID initiatorUUID = initiator.getUniqueId();

        // 不能对自己发起投票
        if (initiatorUUID.equals(targetUUID)) {
            return "§c你不能对自己发起封禁投票。";
        }

        // 检查目标是否已被封禁（原版ban检查）
        if (Bukkit.getBanList(BanList.Type.NAME).isBanned(target.getName())) {
            return "§c玩家 " + target.getName() + " 已经被封禁了。";
        }

        // 检查是否已有活跃投票
        if (activeVotes.containsKey(targetUUID)) {
            return "§c玩家 " + target.getName() + " 已经有一个进行中的投票了。";
        }

        // 检查发起者冷却时间
        long now = System.currentTimeMillis();
        int playerCooldownMinutes = config.getInt("temp-ban-vote.player-cooldown-minutes", 10);
        if (playerCooldowns.containsKey(initiatorUUID)) {
            long lastVote = playerCooldowns.get(initiatorUUID);
            long cooldownMs = playerCooldownMinutes * 60L * 1000L;
            if (now - lastVote < cooldownMs) {
                long remainingMinutes = (cooldownMs - (now - lastVote)) / 60000L + 1;
                return "§c你需要等待 " + remainingMinutes + " 分钟后才能再次发起投票。";
            }
        }

        // 检查目标玩家冷却时间
        int targetCooldownMinutes = config.getInt("temp-ban-vote.target-cooldown-minutes", 30);
        if (targetCooldowns.containsKey(targetUUID)) {
            long lastTargeted = targetCooldowns.get(targetUUID);
            long cooldownMs = targetCooldownMinutes * 60L * 1000L;
            if (now - lastTargeted < cooldownMs) {
                long remainingMinutes = (cooldownMs - (now - lastTargeted)) / 60000L + 1;
                return "§c玩家 " + target.getName() + " 最近已被投票过，请等待 " + remainingMinutes + " 分钟后再试。";
            }
        }

        // 创建投票会话，使用唯一 ID 防止多场投票互相串票
        String voteId = generateVoteId();
        VoteSession session = new VoteSession(voteId, initiatorUUID, targetUUID, target.getName(), reason);
        if (activeVotes.putIfAbsent(targetUUID, session) != null) {
            return "§c玩家 " + target.getName() + " 已经有一个进行中的投票了。";
        }

        // 记录发起者冷却
        playerCooldowns.put(initiatorUUID, now);

        // 广播投票开始消息（使用可点击消息）
        String displayReason = reason != null ? reason : "未指定理由";

        if (config.getBoolean("temp-ban-vote.broadcast-results", true)) {
            // 先发送普通消息通知
            String startMessage = config.getString("temp-ban-vote.vote-start-message",
                "&e玩家 &f{target} &e被发起封禁投票！\n&7理由: &f{reason}")
                .replace("{target}", targetName)
                .replace("{reason}", displayReason)
                .replace("{vote_id}", voteId);
            Bukkit.broadcastMessage(startMessage.replace('&', '§'));

            // 然后给每个在线玩家发送携带投票 ID 的可点击按钮
            String agreeCmd = "/tdban vote " + voteId + " agree";
            String disagreeCmd = "/tdban vote " + voteId + " disagree";

            for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                // 跳过发起者和目标玩家
                if (onlinePlayer.getUniqueId().equals(initiatorUUID) ||
                    onlinePlayer.getUniqueId().equals(targetUUID)) {
                    continue;
                }

                // 发送可点击的投票消息（切换到接收玩家线程）
                runForPlayer(onlinePlayer, () -> ClickableMessage.sendVoteMessage(
                    onlinePlayer,
                    "&7请点击下方按钮投票：",
                    agreeCmd,
                    disagreeCmd,
                    "&a点击同意封禁 " + targetName,
                    "&c点击反对封禁 " + targetName
                ));
            }
        }

        // 记录日志
        if (config.getBoolean("temp-ban-vote.log-actions", true)) {
            plugin.getLogger().info("[TempBanVote] " + initiator.getName() + " 发起了对 " + target.getName() + " 的封禁投票，理由: " + reason);
        }

        return null; // null 表示成功
    }

    /**
     * 兼容旧命令：仅在当前只有一场投票时使用。
     */
    public String castVote(Player voter, boolean agree) {
        FileConfiguration config = plugin.getConfig();
        if (!config.getBoolean("temp-ban-vote.enabled", true)) {
            return "§c临时封禁投票功能未启用。";
        }
        if (activeVotes.isEmpty()) {
            return "§c当前没有进行中的投票。";
        }
        if (activeVotes.size() > 1) {
            return "§c当前有多场投票，请使用 /tdban vote <投票ID> <agree|disagree>。";
        }

        VoteSession session = activeVotes.values().iterator().next();
        return castVote(voter, session.getVoteId(), agree);
    }

    /**
     * 玩家对指定 ID 的投票进行投票。
     *
     * @param voter 投票玩家
     * @param voteId 投票唯一 ID
     * @param agree 是否同意
     * @return 投票结果消息
     */
    public String castVote(Player voter, String voteId, boolean agree) {
        FileConfiguration config = plugin.getConfig();
        if (!config.getBoolean("temp-ban-vote.enabled", true)) {
            return "§c临时封禁投票功能未启用。";
        }

        Map.Entry<UUID, VoteSession> entry = findVoteById(voteId);
        if (entry == null) {
            return "§c未找到该投票，可能已经结束。";
        }

        UUID targetUUID = entry.getKey();
        VoteSession session = entry.getValue();
        synchronized (session) {
            if (session.hasVoted(voter.getUniqueId())) {
                return "§c你已经投过票了。";
            }
            if (voter.getUniqueId().equals(targetUUID)) {
                return "§c你不能参与针对自己的投票。";
            }

            session.addVote(voter.getUniqueId(), agree);
            checkVoteResult(targetUUID, session);
        }

        return agree ? "§a你已同意封禁。" : "§c你已反对封禁。";
    }

    private Map.Entry<UUID, VoteSession> findVoteById(String voteId) {
        if (voteId == null || voteId.isBlank()) {
            return null;
        }
        for (Map.Entry<UUID, VoteSession> entry : activeVotes.entrySet()) {
            if (entry.getValue().getVoteId().equalsIgnoreCase(voteId)) {
                return entry;
            }
        }
        return null;
    }

    private String generateVoteId() {
        String voteId;
        do {
            voteId = UUID.randomUUID().toString().substring(0, 8);
        } while (findVoteById(voteId) != null);
        return voteId;
    }

    /**
     * 检查投票结果
     */
    private void checkVoteResult(UUID targetUUID, VoteSession session) {
        FileConfiguration config = plugin.getConfig();

        int onlinePlayers = Bukkit.getOnlinePlayers().size();
        int agreeCount = session.getAgreeCount();

        double requiredPercentage = config.getDouble("temp-ban-vote.required-agree-percentage", 0.5);
        int minAgreePlayers = config.getInt("temp-ban-vote.min-agree-players", 3);

        // 计算同意比例（基于在线玩家数）
        double agreePercentage = onlinePlayers > 0 ? (double) agreeCount / onlinePlayers : 0;

        // 检查是否达到通过条件
        if (agreePercentage >= requiredPercentage && agreeCount >= minAgreePlayers) {
            endVote(targetUUID, true);
        }
    }

    /**
     * 结束投票
     */
    private void endVote(UUID targetUUID, boolean passed) {
        VoteSession session = activeVotes.remove(targetUUID);
        if (session == null) return;

        FileConfiguration config = plugin.getConfig();
        String targetName = session.getTargetName();

        if (passed) {
            // 投票通过，执行原版封禁
            int durationMinutes = config.getInt("temp-ban-vote.default-duration-minutes", 60);
            String reason = session.getReason();

            // 使用原版 ban 机制
            banPlayerWithVanilla(targetUUID, targetName, reason, durationMinutes);

            // 记录目标冷却
            targetCooldowns.put(targetUUID, System.currentTimeMillis());

            // 广播结果
            String durationStr = formatDuration(durationMinutes);
            String passMessage = config.getString("temp-ban-vote.vote-pass-message",
                "&c投票通过！玩家 &f{target} &c已被封禁 &f{duration}")
                .replace("{target}", targetName)
                .replace("{duration}", durationStr);

            if (config.getBoolean("temp-ban-vote.broadcast-results", true)) {
                Bukkit.broadcastMessage(passMessage.replace('&', '§'));
            }

            // 记录日志
            if (config.getBoolean("temp-ban-vote.log-actions", true)) {
                plugin.getLogger().info("[TempBanVote] 投票通过，玩家 " + targetName + " 被原版封禁 " + durationStr);
            }

        } else {
            // 投票未通过
            String failMessage = config.getString("temp-ban-vote.vote-fail-message",
                "&e投票未通过。同意票数: &f{agree}&e，反对票数: &f{disagree}")
                .replace("{agree}", String.valueOf(session.getAgreeCount()))
                .replace("{disagree}", String.valueOf(session.getDisagreeCount()));

            if (config.getBoolean("temp-ban-vote.broadcast-results", true)) {
                Bukkit.broadcastMessage(failMessage.replace('&', '§'));
            }

            if (config.getBoolean("temp-ban-vote.log-actions", true)) {
                plugin.getLogger().info("[TempBanVote] 投票未通过，目标: " + targetName);
            }
        }
    }

    /**
     * 使用原版 /ban 机制封禁玩家
     */
    private void banPlayerWithVanilla(UUID playerUUID, String playerName, String reason, int durationMinutes) {
        // 计算封禁到期时间
        long banEndTime = System.currentTimeMillis() + (durationMinutes * 60L * 1000L);

        // 记录到本插件的管理列表
        pluginBannedPlayers.put(playerUUID, banEndTime);

        // 构建封禁消息
        String banMessage = plugin.getConfig().getString("temp-ban-vote.ban-message",
            "你已被玩家投票封禁！理由: {reason} 时长: {duration} 如有异议请联系管理员")
            .replace("{reason}", reason != null ? reason : "未指定理由")
            .replace("{duration}", formatDuration(durationMinutes));

        // 使用原版 BanList 封禁
        BanList banList = Bukkit.getBanList(BanList.Type.NAME);
        Date banExpireDate = new Date(banEndTime);
        banList.addBan(playerName, banMessage, banExpireDate, "TempBanVote");

        // 如果玩家在线，切换到目标玩家所属线程后踢出
        Player target = Bukkit.getPlayer(playerUUID);
        if (target != null && target.isOnline()) {
            String kickMessage = banMessage.replace('&', '§');
            runForPlayer(target, () -> target.kickPlayer(kickMessage));
        }
    }

    private void runForPlayer(Player player, Runnable action) {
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
     * 手动解封玩家（管理员使用）
     */
    public boolean unbanPlayer(String playerName) {
        // 从原版 ban 列表中移除
        BanList banList = Bukkit.getBanList(BanList.Type.NAME);
        if (!banList.isBanned(playerName)) {
            return false;
        }

        banList.pardon(playerName);

        // 从本插件记录中移除
        OfflinePlayer player = Bukkit.getOfflinePlayer(playerName);
        if (player.hasPlayedBefore()) {
            pluginBannedPlayers.remove(player.getUniqueId());
        }

        return true;
    }

    /**
     * 调整封禁时间（管理员使用）
     *
     * @param playerName 玩家名
     * @param newDurationMinutes 新的封禁时长（分钟），从当前时间开始计算
     * @return 是否成功调整
     */
    public boolean adjustBanTime(String playerName, int newDurationMinutes) {
        BanList banList = Bukkit.getBanList(BanList.Type.NAME);

        if (!banList.isBanned(playerName)) {
            return false;
        }

        OfflinePlayer player = Bukkit.getOfflinePlayer(playerName);
        if (!player.hasPlayedBefore()) {
            return false;
        }

        UUID playerUUID = player.getUniqueId();

        if (newDurationMinutes <= 0) {
            // 解封
            banList.pardon(playerName);
            pluginBannedPlayers.remove(playerUUID);
            return true;
        }

        // 计算新的封禁到期时间
        long newEndTime = System.currentTimeMillis() + (newDurationMinutes * 60L * 1000L);
        pluginBannedPlayers.put(playerUUID, newEndTime);

        // 更新原版 ban 的过期时间
        String reason = banList.getBanEntry(playerName) != null
            ? banList.getBanEntry(playerName).getReason()
            : "封禁时间被管理员调整";

        banList.pardon(playerName);
        banList.addBan(playerName, reason, new Date(newEndTime), "TempBanVote");

        return true;
    }

    /**
     * 检查玩家是否被本插件封禁
     */
    public boolean isPluginBanned(UUID playerUUID) {
        Long banEndTime = pluginBannedPlayers.get(playerUUID);
        if (banEndTime == null) return false;

        if (System.currentTimeMillis() >= banEndTime) {
            pluginBannedPlayers.remove(playerUUID);
            return false;
        }

        return true;
    }

    /**
     * 获取封禁剩余时间（分钟）
     */
    public long getRemainingBanTime(UUID playerUUID) {
        Long banEndTime = pluginBannedPlayers.get(playerUUID);
        if (banEndTime == null) return 0;

        long remaining = banEndTime - System.currentTimeMillis();
        return remaining > 0 ? remaining / 60000L : 0;
    }

    /**
     * 获取活跃投票信息
     */
    public Map<UUID, VoteSession> getActiveVotes() {
        return new HashMap<>(activeVotes);
    }

    /**
     * 获取本插件管理的封禁列表
     */
    public Map<UUID, Long> getPluginBannedPlayers() {
        // 清理过期的封禁
        long now = System.currentTimeMillis();
        pluginBannedPlayers.entrySet().removeIf(entry -> now >= entry.getValue());
        return new HashMap<>(pluginBannedPlayers);
    }

    /**
     * 格式化时长
     */
    private String formatDuration(int minutes) {
        if (minutes < 60) {
            return minutes + "分钟";
        } else if (minutes < 1440) {
            int hours = minutes / 60;
            int mins = minutes % 60;
            return mins > 0 ? hours + "小时" + mins + "分钟" : hours + "小时";
        } else {
            int days = minutes / 1440;
            int hours = (minutes % 1440) / 60;
            return hours > 0 ? days + "天" + hours + "小时" : days + "天";
        }
    }

    /**
     * 清理所有数据（插件禁用时调用）
     */
    public void cleanup() {
        activeVotes.clear();
        playerCooldowns.clear();
        targetCooldowns.clear();

        if (voteCheckTask != null) {
            if (voteCheckTask instanceof org.bukkit.scheduler.BukkitTask) {
                ((org.bukkit.scheduler.BukkitTask) voteCheckTask).cancel();
            } else if (voteCheckTask instanceof io.papermc.paper.threadedregions.scheduler.ScheduledTask) {
                ((io.papermc.paper.threadedregions.scheduler.ScheduledTask) voteCheckTask).cancel();
            }
        }

        if (unbanCheckTask != null) {
            if (unbanCheckTask instanceof org.bukkit.scheduler.BukkitTask) {
                ((org.bukkit.scheduler.BukkitTask) unbanCheckTask).cancel();
            } else if (unbanCheckTask instanceof io.papermc.paper.threadedregions.scheduler.ScheduledTask) {
                ((io.papermc.paper.threadedregions.scheduler.ScheduledTask) unbanCheckTask).cancel();
            }
        }
    }

    /**
     * 投票会话类
     */
    public static class VoteSession {
        private final String voteId;
        private final UUID initiatorUUID;
        private final UUID targetUUID;
        private final String targetName;
        private final String reason;
        private final long startTime;
        private final Set<UUID> agreeVotes = ConcurrentHashMap.<UUID>newKeySet();
        private final Set<UUID> disagreeVotes = ConcurrentHashMap.<UUID>newKeySet();

        public VoteSession(String voteId, UUID initiatorUUID, UUID targetUUID, String targetName, String reason) {
            this.voteId = voteId;
            this.initiatorUUID = initiatorUUID;
            this.targetUUID = targetUUID;
            this.targetName = targetName;
            this.reason = reason != null ? reason : "未指定理由";
            this.startTime = System.currentTimeMillis();
        }

        public void addVote(UUID voterUUID, boolean agree) {
            if (agree) {
                agreeVotes.add(voterUUID);
                disagreeVotes.remove(voterUUID);
            } else {
                disagreeVotes.add(voterUUID);
                agreeVotes.remove(voterUUID);
            }
        }

        public boolean hasVoted(UUID voterUUID) {
            return agreeVotes.contains(voterUUID) || disagreeVotes.contains(voterUUID);
        }

        public int getAgreeCount() {
            return agreeVotes.size();
        }

        public int getDisagreeCount() {
            return disagreeVotes.size();
        }

        public String getVoteId() {
            return voteId;
        }

        public long getStartTime() {
            return startTime;
        }

        public String getTargetName() {
            return targetName;
        }

        public String getReason() {
            return reason;
        }
    }
}
