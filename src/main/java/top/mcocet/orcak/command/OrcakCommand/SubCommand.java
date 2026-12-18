package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.command.CommandSender;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * /orcak 子命令接口，每个子命令独占一个实现类
 */
public interface SubCommand {

    /** 子命令名称（不含斜杠） */
    String name();

    /** 使用该子命令所需权限，默认要求管理员权限 */
    default String permission() {
        return "orcak.admin";
    }

    /** 执行子命令，args[0] 为子命令本身 */
    boolean execute(CommandContext context, CommandSender sender, String[] args);

    default List<String> tabComplete(CommandContext context, CommandSender sender, String[] args) {
        return Collections.emptyList();
    }

    default void onPlayerQuit(UUID playerId) {
    }

    default void cleanup() {
    }
}
