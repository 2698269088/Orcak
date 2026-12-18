package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import top.mcocet.orcak.listener.GameModeLockListener;

import java.util.List;

/**
 * /orcak gamemode <lock|unlock> <玩家> [模式] - 锁定/解锁玩家游戏模式（持久化）
 */
public class GameModeCommand implements SubCommand {

    @Override
    public String name() {
        return "gamemode";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.gamemode")) {
            context.sendNoPermission(sender);
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage("§c用法: /orcak gamemode <lock|unlock> <玩家> [模式]");
            sender.sendMessage("§7示例: /orcak gamemode lock Steve survival");
            sender.sendMessage("§7示例: /orcak gamemode unlock Steve");
            return true;
        }

        String action = args[1].toLowerCase();
        if (action.equals("lock")) {
            if (args.length < 4) {
                sender.sendMessage("§c用法: /orcak gamemode lock <玩家> <模式>");
                sender.sendMessage("§7可用模式: survival, creative, adventure, spectator");
                return true;
            }

            String playerName = args[2];
            Player targetPlayer = Bukkit.getPlayer(playerName);
            if (targetPlayer == null || !targetPlayer.isOnline()) {
                sender.sendMessage("§c玩家 " + playerName + " 不在线。");
                return true;
            }

            String modeStr = args[3].toLowerCase();
            GameMode gameMode = parseGameMode(modeStr);
            if (gameMode == null) {
                sender.sendMessage("§c无效的游戏模式: " + modeStr);
                sender.sendMessage("§7可用模式: survival, creative, adventure, spectator");
                return true;
            }

            context.getPlugin().lockPlayerGameMode(targetPlayer, gameMode);
            targetPlayer.setGameMode(gameMode);

            sender.sendMessage("§a已锁定玩家 " + targetPlayer.getName() + " 的游戏模式为: " + GameModeLockListener.getGameModeName(gameMode));
            targetPlayer.sendMessage("§e管理员已锁定你的游戏模式为: " + GameModeLockListener.getGameModeName(gameMode));
            targetPlayer.sendMessage("§7你将无法修改游戏模式，直到管理员解锁。");

            context.getPlugin().getLogger().info("[GameModeLock] " + sender.getName() + " 锁定了 " + targetPlayer.getName()
                + " 的游戏模式为: " + GameModeLockListener.getGameModeName(gameMode));
        } else if (action.equals("unlock")) {
            if (args.length < 3) {
                sender.sendMessage("§c用法: /orcak gamemode unlock <玩家>");
                return true;
            }

            String playerName = args[2];
            Player targetPlayer = Bukkit.getPlayer(playerName);
            if (targetPlayer == null || !targetPlayer.isOnline()) {
                sender.sendMessage("§c玩家 " + playerName + " 不在线。");
                return true;
            }

            if (!context.getPlugin().isPlayerGameModeLocked(targetPlayer)) {
                sender.sendMessage("§c玩家 " + playerName + " 的游戏模式未被锁定。");
                return true;
            }

            GameMode lockedMode = context.getPlugin().getLockedGameMode(targetPlayer);
            context.getPlugin().unlockPlayerGameMode(targetPlayer);

            sender.sendMessage("§a已解锁玩家 " + targetPlayer.getName() + " 的游戏模式（之前锁定为: "
                + GameModeLockListener.getGameModeName(lockedMode) + "）");
            targetPlayer.sendMessage("§a管理员已解锁你的游戏模式，现在可以自由切换了。");

            context.getPlugin().getLogger().info("[GameModeLock] " + sender.getName() + " 解锁了 " + targetPlayer.getName() + " 的游戏模式");
        } else {
            sender.sendMessage("§c未知操作: " + action);
            sender.sendMessage("§7请使用 lock 或 unlock");
        }
        return true;
    }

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

    @Override
    public List<String> tabComplete(CommandContext context, CommandSender sender, String[] args) {
        if (args.length == 2) {
            return context.filter(CommandContext.mutableList("lock", "unlock"), args[1]);
        }
        if (args.length == 3) {
            return context.onlinePlayerNames(args[2]);
        }
        if (args.length == 4 && args[1].equalsIgnoreCase("lock")) {
            return context.filter(CommandContext.mutableList("survival", "creative", "adventure", "spectator"), args[3]);
        }
        return List.of();
    }
}
