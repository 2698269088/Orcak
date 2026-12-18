package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.command.CommandSender;
import top.mcocet.orcak.command.FillCommand;

/**
 * /orcak fill ... - 无方块数量限制的区域填充（委托给 FillCommand）
 */
public class FillSubCommand implements SubCommand {

    @Override
    public String name() {
        return "fill";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
        if (!sender.hasPermission("orcak.admin.fill")) {
            context.sendNoPermission(sender);
            return true;
        }

        String[] fillArgs = new String[args.length - 1];
        System.arraycopy(args, 1, fillArgs, 0, args.length - 1);

        FillCommand fillCommand = new FillCommand(context.getPlugin());
        fillCommand.onCommand(sender, null, "fill", fillArgs);
        return true;
    }
}
