package top.mcocet.orcak.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import top.mcocet.orcak.Orcak;
import top.mcocet.orcak.util.TempBanManager;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 临时封禁投票命令
 * /tdban <玩家名> [理由] - 发起封禁投票
 * /tdban agree - 同意封禁
 * /tdban disagree - 反对封禁
 * /tdban vote <投票ID> <agree|disagree> - 对指定投票投票
 * /tdban agree|disagree - 仅有一场投票时的快捷方式
 */
public class TempBanCommand implements CommandExecutor, TabCompleter {

    private final Orcak plugin;
    private final TempBanManager tempBanManager;

    public TempBanCommand(Orcak plugin, TempBanManager tempBanManager) {
        this.plugin = plugin;
        this.tempBanManager = tempBanManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // 检查功能是否启用
        if (!plugin.getConfigManager().getConfig().getBoolean("temp-ban-vote.enabled", true)) {
            sender.sendMessage("§c临时封禁投票功能未启用。");
            return true;
        }

        // 检查是否是玩家
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家使用。");
            return true;
        }

        Player player = (Player) sender;

        if (args.length == 0) {
            sendHelp(player);
            return true;
        }

        String firstArg = args[0].toLowerCase();

        switch (firstArg) {
            case "agree":
                handleAgree(player);
                break;
            case "disagree":
                handleDisagree(player);
                break;
            case "vote":
                if (args.length >= 3) {
                    handleVote(player, args[1], args[2]);
                } else if (args.length == 2) {
                    String voteChoice = args[1].toLowerCase();
                    if (voteChoice.equals("agree") || voteChoice.equals("a")) {
                        handleAgree(player);
                    } else if (voteChoice.equals("disagree") || voteChoice.equals("d")) {
                        handleDisagree(player);
                    } else {
                        player.sendMessage("§c用法: /tdban vote <投票ID> <agree|disagree>");
                    }
                } else {
                    player.sendMessage("§c用法: /tdban vote <投票ID> <agree|disagree>");
                }
                break;
            case "help":
                sendHelp(player);
                break;
            default:
                // 默认视为发起投票: /tdban <玩家名> [理由]
                handleStartVote(player, args);
                break;
        }

        return true;
    }

    /**
     * 处理发起投票
     */
    private void handleStartVote(Player initiator, String[] args) {
        // 第一个参数是目标玩家名
        String targetName = args[0];

        // 构建理由（从第二个参数开始）
        String reason;
        if (args.length > 1) {
            StringBuilder reasonBuilder = new StringBuilder();
            for (int i = 1; i < args.length; i++) {
                if (i > 1) {
                    reasonBuilder.append(" ");
                }
                reasonBuilder.append(args[i]);
            }
            reason = reasonBuilder.toString();
        } else {
            reason = "未指定理由";
        }

        // 发起投票
        String result = tempBanManager.startVote(initiator, targetName, reason);

        if (result != null) {
            // 发起失败，返回错误消息
            initiator.sendMessage(result);
        } else {
            // 发起成功
            initiator.sendMessage("§a你已成功发起对 " + targetName + " 的封禁投票。");
        }
    }

    /**
     * 处理同意投票
     */
    private void handleAgree(Player player) {
        String result = tempBanManager.castVote(player, true);
        player.sendMessage(result.replace('&', '§'));
    }

    /**
     * 处理反对投票
     */
    private void handleDisagree(Player player) {
        String result = tempBanManager.castVote(player, false);
        player.sendMessage(result.replace('&', '§'));
    }

    private void handleVote(Player player, String voteId, String choice) {
        String normalized = choice.toLowerCase();
        if (!normalized.equals("agree") && !normalized.equals("a")
            && !normalized.equals("disagree") && !normalized.equals("d")) {
            player.sendMessage("§c用法: /tdban vote <投票ID> <agree|disagree>");
            return;
        }

        boolean agree = normalized.equals("agree") || normalized.equals("a");
        String result = tempBanManager.castVote(player, voteId, agree);
        player.sendMessage(result.replace('&', '§'));
    }

    /**
     * 发送帮助信息
     */
    private void sendHelp(Player player) {
        player.sendMessage("§6========== §e临时封禁投票 §6==========");
        player.sendMessage("§7/tdban <玩家名> [理由] - 发起封禁投票");
        player.sendMessage("§7/tdban agree - 同意当前投票");
        player.sendMessage("§7/tdban disagree - 反对当前投票");
        player.sendMessage("§7/tdban vote <投票ID> <agree|disagree> - 对指定投票投票");
        player.sendMessage("§7/tdban agree|disagree - 仅有一场投票时的快捷方式");
        player.sendMessage("§7/tdban help - 显示此帮助");
        player.sendMessage("§6================================");
        player.sendMessage("§7说明: 当同意票数达到在线玩家的50%且不少于3人时，目标玩家将被临时封禁。");
        player.sendMessage("§7你也可以点击聊天栏中的 [同意] / [拒绝] 按钮直接投票！");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player)) {
            return new ArrayList<>();
        }

        if (args.length == 1) {
            // 第一个参数：玩家名或 agree/disagree/help/vote
            List<String> suggestions = new ArrayList<>();

            // 添加命令选项
            suggestions.add("agree");
            suggestions.add("disagree");
            suggestions.add("vote");
            suggestions.add("help");

            // 添加在线玩家名
            String partial = args[0].toLowerCase();
            suggestions.addAll(
                Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase().startsWith(partial))
                    .collect(Collectors.toList())
            );

            return suggestions.stream()
                .filter(s -> s.toLowerCase().startsWith(partial))
                .collect(Collectors.toList());
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("vote")) {
            List<String> suggestions = new ArrayList<>();
            suggestions.add("agree");
            suggestions.add("disagree");
            tempBanManager.getActiveVotes().values().stream()
                .map(TempBanManager.VoteSession::getVoteId)
                .forEach(suggestions::add);
            String partial = args[1].toLowerCase();
            return suggestions.stream()
                .filter(s -> s.toLowerCase().startsWith(partial))
                .collect(Collectors.toList());
        }

        if (args.length == 3 && args[0].equalsIgnoreCase("vote")) {
            List<String> suggestions = new ArrayList<>();
            suggestions.add("agree");
            suggestions.add("disagree");
            String partial = args[2].toLowerCase();
            return suggestions.stream()
                .filter(s -> s.toLowerCase().startsWith(partial))
                .collect(Collectors.toList());
        }

        return new ArrayList<>();
    }
}
