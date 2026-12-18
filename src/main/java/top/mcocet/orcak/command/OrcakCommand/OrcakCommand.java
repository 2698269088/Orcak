package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import top.mcocet.orcak.Orcak;
import top.mcocet.orcak.util.DatabaseManager;
import top.mcocet.orcak.util.TempBanManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Orcak 母命令调度器
 * 仅负责权限检查、子命令分发与 Tab 补全，具体逻辑由各子命令类实现
 */
public class OrcakCommand implements CommandExecutor, TabCompleter {

    private final CommandContext context;
    private final Map<String, SubCommand> subCommands = new LinkedHashMap<>();
    private final HelpCommand helpCommand = new HelpCommand();

    public OrcakCommand(Orcak plugin, DatabaseManager databaseManager, TempBanManager tempBanManager) {
        this.context = new CommandContext(plugin, databaseManager, tempBanManager);

        register(new SyncCommand());
        register(new SetCommand());
        register(new ColorCommand());
        register(new MuteCommand());
        register(new UnmuteCommand());
        register(new MuteAllCommand());
        register(new SayCommand());
        register(new FollowCommand(context));
        register(new GameModeCommand());
        register(new ReloadCommand());
        register(new ListCommand());
        register(new ListAllCommand());
        register(new InfoCommand());
        register(new CrashCommand());
        register(new LockPosCommand());
        register(new UnlockPosCommand());
        register(new AddBannedCommand());
        register(new RemoveBannedCommand());
        register(new ListBannedCommand());
        register(new FillSubCommand());
        register(new MigrateCommand());
        register(new DeleteCommand());
        register(new GuiCommand());
        register(new TitleSubCommand());
        register(new UnbanCommand());
        register(new AdjustBanCommand());
        register(new GroundCommand(context));
        register(new VanishSubCommand());
        register(new InvSeeSubCommand());
        register(new EnderChestSubCommand());
        register(helpCommand);
    }

    private void register(SubCommand command) {
        subCommands.put(command.name().toLowerCase(), command);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!sender.hasPermission("orcak.admin")) {
                sender.sendMessage("§c你没有权限使用此命令。");
                return true;
            }
            helpCommand.execute(context, sender, new String[] {"help"});
            return true;
        }

        SubCommand subCommand = subCommands.get(args[0].toLowerCase());
        if (subCommand == null) {
            if (!sender.hasPermission("orcak.admin")) {
                sender.sendMessage("§c你没有权限使用此命令。");
                return true;
            }
            helpCommand.execute(context, sender, args);
            return true;
        }

        String requiredPermission = subCommand.permission();
        if (requiredPermission != null && !requiredPermission.isEmpty()
            && !sender.hasPermission(requiredPermission)) {
            sender.sendMessage("§c你没有权限使用此命令。");
            return true;
        }
        return subCommand.execute(context, sender, args);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            return subCommands.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(partial))
                .filter(entry -> canUse(sender, entry.getValue()))
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
        }

        SubCommand subCommand = subCommands.get(args[0].toLowerCase());
        if (subCommand == null || !canUse(sender, subCommand)) {
            return new ArrayList<>();
        }
        return subCommand.tabComplete(context, sender, args);
    }

    private boolean canUse(CommandSender sender, SubCommand subCommand) {
        String requiredPermission = subCommand.permission();
        return requiredPermission == null || requiredPermission.isEmpty()
            || sender.hasPermission(requiredPermission);
    }

    /**
     * 玩家退出时清理各子命令持有的任务与状态
     */
    public void cleanupPlayerState(Player player) {
        for (SubCommand subCommand : subCommands.values()) {
            subCommand.onPlayerQuit(player.getUniqueId());
        }
    }

    /**
     * 插件禁用时取消全部任务并释放临时状态
     */
    public void cleanupAll() {
        for (SubCommand subCommand : subCommands.values()) {
            subCommand.cleanup();
        }
    }
}
