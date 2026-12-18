package top.mcocet.orcak.command.OrcakCommand;

import org.bukkit.command.CommandSender;

/**
 * /orcak help - 显示 Orcak 管理命令帮助
 */
public class HelpCommand implements SubCommand {

    @Override
    public String name() {
        return "help";
    }

    @Override
    public boolean execute(CommandContext context, CommandSender sender, String[] args) {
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
        sender.sendMessage("§7/orcak vanish - 切换隐身状态");
        sender.sendMessage("§7/orcak invsee <玩家> - 查看并管理玩家背包");
        sender.sendMessage("§7/orcak ec [玩家] - 打开自己的末影箱或查看他人末影箱");
        sender.sendMessage("§7/orcak reload - 重载配置文件");
        sender.sendMessage("§6================================");
        return true;
    }
}
