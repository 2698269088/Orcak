package top.mcocet.orcak.command.OrcakCommand;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import top.mcocet.orcak.Orcak;
import top.mcocet.orcak.util.DatabaseManager;
import top.mcocet.orcak.util.TempBanManager;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 子命令共享的上下文与通用工具
 */
public final class CommandContext {

    public static final List<String> COLOR_CODES = List.of(
        "&0", "&1", "&2", "&3", "&4", "&5", "&6", "&7",
        "&8", "&9", "&a", "&b", "&c", "&d", "&e", "&f");

    private final Orcak plugin;
    private final DatabaseManager databaseManager;
    private final TempBanManager tempBanManager;

    public CommandContext(Orcak plugin, DatabaseManager databaseManager, TempBanManager tempBanManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
        this.tempBanManager = tempBanManager;
    }

    public Orcak getPlugin() {
        return plugin;
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public TempBanManager getTempBanManager() {
        return tempBanManager;
    }

    public void sendNoPermission(CommandSender sender) {
        sender.sendMessage("§c你没有权限执行此操作。");
    }

    public List<String> filter(List<String> options, String partial) {
        String lower = partial == null ? "" : partial.toLowerCase();
        return options.stream()
            .filter(option -> option.toLowerCase().startsWith(lower))
            .collect(Collectors.toList());
    }

    public List<String> onlinePlayerNames(String partial) {
        String lower = partial == null ? "" : partial.toLowerCase();
        return Bukkit.getOnlinePlayers().stream()
            .map(Player::getName)
            .filter(name -> name.toLowerCase().startsWith(lower))
            .collect(Collectors.toList());
    }

    public List<String> colorCodeCompletions(String partial) {
        return COLOR_CODES.stream()
            .filter(code -> code.startsWith(partial))
            .collect(Collectors.toList());
    }

    public static ArrayList<String> mutableList(String... values) {
        ArrayList<String> list = new ArrayList<>();
        for (String value : values) {
            list.add(value);
        }
        return list;
    }

    /**
     * 将通知任务调度到命令发送者所属的线程（Folia 兼容）
     */
    public void runForSender(CommandSender sender, Runnable action) {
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

    public void cancelTask(Object task) {
        if (task instanceof BukkitTask) {
            ((BukkitTask) task).cancel();
        } else if (task instanceof ScheduledTask) {
            ((ScheduledTask) task).cancel();
        }
    }
}
