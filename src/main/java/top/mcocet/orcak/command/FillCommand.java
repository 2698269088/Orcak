package top.mcocet.orcak.command;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import top.mcocet.orcak.Orcak;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 无方块数量限制的 /fill 命令执行器
 * 用法: /fill <x1> <y1> <z1> <x2> <y2> <z2> <方块> [replace|outline|hollow|destroy|keep] [替换方块]
 */
public class FillCommand implements CommandExecutor, TabCompleter {

    private final Orcak plugin;
    // 每批次处理的方块数量，避免客户端数据包溢出
    private static final int BATCH_SIZE = 10000;
    // 每批次之间的延迟（tick）
    private static final long BATCH_DELAY = 5L;

    public FillCommand(Orcak plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("orcak.admin.fill")) {
            sender.sendMessage("§c你没有权限使用此命令。");
            return true;
        }

        if (args.length < 7) {
            sender.sendMessage("§c用法: /fill <x1> <y1> <z1> <x2> <y2> <z2> <方块> [模式] [替换方块]");
            sender.sendMessage("§7模式: replace(默认), outline, hollow, destroy, keep");
            return true;
        }

        // 解析坐标
        Location loc1;
        Location loc2;
        try {
            loc1 = parseLocation(sender, args[0], args[1], args[2]);
            loc2 = parseLocation(sender, args[3], args[4], args[5]);
        } catch (Exception e) {
            sender.sendMessage("§c坐标格式错误: " + e.getMessage());
            return true;
        }

        if (loc1 == null || loc2 == null) {
            sender.sendMessage("§c无法解析坐标，请确保坐标格式正确。");
            return true;
        }

        if (loc1.getWorld() == null || loc2.getWorld() == null) {
            sender.sendMessage("§c无法获取世界信息。");
            return true;
        }

        // 解析方块类型
        Material material = parseMaterial(args[6]);
        if (material == null || !material.isBlock()) {
            sender.sendMessage("§c无效的方块类型: " + args[6]);
            return true;
        }

        // 解析模式
        FillMode mode = FillMode.REPLACE;
        Material replaceMaterial = null;

        if (args.length >= 8) {
            try {
                mode = FillMode.valueOf(args[7].toUpperCase());
            } catch (IllegalArgumentException e) {
                sender.sendMessage("§c无效的填充模式: " + args[7]);
                sender.sendMessage("§7可用模式: replace, outline, hollow, destroy, keep");
                return true;
            }
        }

        // 解析替换方块（replace 模式下使用）
        if (args.length >= 9 && mode == FillMode.REPLACE) {
            replaceMaterial = parseMaterial(args[8]);
            if (replaceMaterial == null || !replaceMaterial.isBlock()) {
                sender.sendMessage("§c无效的替换方块类型: " + args[8]);
                return true;
            }
        }

        // 计算边界
        int minX = Math.min(loc1.getBlockX(), loc2.getBlockX());
        int minY = Math.min(loc1.getBlockY(), loc2.getBlockY());
        int minZ = Math.min(loc1.getBlockZ(), loc2.getBlockZ());
        int maxX = Math.max(loc1.getBlockX(), loc2.getBlockX());
        int maxY = Math.max(loc1.getBlockY(), loc2.getBlockY());
        int maxZ = Math.max(loc1.getBlockZ(), loc2.getBlockZ());

        World world = loc1.getWorld();

        // Folia 必须按区块派发方块操作，不能在命令执行者区域扫描整个区域
        if (plugin.isFolia()) {
            executeFoliaFill(sender, world, minX, minY, minZ, maxX, maxY, maxZ,
                mode, material, replaceMaterial);
            return true;
        }

        // 收集所有需要处理的方块位置（只存储坐标和类型，不存储 Block 对象）
        List<BlockPos> positions = new ArrayList<>();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    Block block = world.getBlockAt(x, y, z);
                    BlockOpType opType = getBlockOpType(block, x, y, z, minX, minY, minZ, maxX, maxY, maxZ, mode, replaceMaterial);
                    if (opType != null) {
                        positions.add(new BlockPos(x, y, z, opType.targetMaterial, opType.destroy));
                    }
                }
            }
        }

        if (positions.isEmpty()) {
            sender.sendMessage("§e没有需要填充的方块。");
            return true;
        }

        sender.sendMessage("§e正在填充区域... 预计处理 §f" + positions.size() + " §e个方块，分 §f" +
                          ((positions.size() + BATCH_SIZE - 1) / BATCH_SIZE) + " §e批次执行");
        executeBatched(sender, world, positions, 0, mode, material, replaceMaterial);
        return true;
    }

    /**
     * Folia 下按区块调度填充，每个区块只在所属区域线程中读取和修改方块。
     */
    private void executeFoliaFill(CommandSender sender, World world,
                                  int minX, int minY, int minZ,
                                  int maxX, int maxY, int maxZ,
                                  FillMode mode, Material material, Material replaceMaterial) {
        int minChunkX = minX >> 4;
        int maxChunkX = maxX >> 4;
        int minChunkZ = minZ >> 4;
        int maxChunkZ = maxZ >> 4;
        int totalChunks = (maxChunkX - minChunkX + 1) * (maxChunkZ - minChunkZ + 1);

        java.util.concurrent.atomic.AtomicInteger remaining = new java.util.concurrent.atomic.AtomicInteger(totalChunks);
        java.util.concurrent.atomic.AtomicInteger processed = new java.util.concurrent.atomic.AtomicInteger();
        sendToSender(sender, "§e正在填充区域... 共 §f" + totalChunks + " §e个区块，正在按区域执行");

        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                final int cx = chunkX;
                final int cz = chunkZ;
                Bukkit.getRegionScheduler().run(plugin, world, cx, cz, scheduledTask -> {
                    try {
                        int count = applyBoundsInChunk(world, cx, cz,
                            minX, minY, minZ, maxX, maxY, maxZ, mode, material, replaceMaterial);
                        processed.addAndGet(count);
                    } finally {
                        if (remaining.decrementAndGet() == 0) {
                            int total = processed.get();
                            if (total == 0) {
                                sendToSender(sender, "§e没有需要填充的方块。");
                            } else if (mode == FillMode.REPLACE && replaceMaterial != null) {
                                sendToSender(sender, "§a填充完成！已替换 §f" + total + " §a个方块为 §f" + material.name().toLowerCase());
                            } else {
                                sendToSender(sender, "§a填充完成！已处理 §f" + total + " §a个方块");
                            }
                        }
                    }
                });
            }
        }
    }

    private int applyBoundsInChunk(World world, int chunkX, int chunkZ,
                                   int minX, int minY, int minZ,
                                   int maxX, int maxY, int maxZ,
                                   FillMode mode, Material material, Material replaceMaterial) {
        int startX = Math.max(minX, chunkX << 4);
        int endX = Math.min(maxX, (chunkX << 4) + 15);
        int startZ = Math.max(minZ, chunkZ << 4);
        int endZ = Math.min(maxZ, (chunkZ << 4) + 15);
        int processed = 0;

        for (int x = startX; x <= endX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = startZ; z <= endZ; z++) {
                    Block block = world.getBlockAt(x, y, z);
                    BlockOpType opType = getBlockOpType(block, x, y, z,
                        minX, minY, minZ, maxX, maxY, maxZ, mode, replaceMaterial);
                    if (opType == null) {
                        continue;
                    }
                    if (opType.destroy && block.getType() != Material.AIR) {
                        block.breakNaturally();
                    }
                    block.setType(material);
                    processed++;
                }
            }
        }
        return processed;
    }

    private void sendToSender(CommandSender sender, String message) {
        if (!plugin.isFolia()) {
            sender.sendMessage(message);
            return;
        }
        if (sender instanceof Player) {
            Player player = (Player) sender;
            player.getScheduler().run(plugin, task -> player.sendMessage(message), null);
        } else {
            Bukkit.getGlobalRegionScheduler().run(plugin, task -> sender.sendMessage(message));
        }
    }

    /**
     * 获取方块操作类型，如果不需处理则返回 null
     */
    private BlockOpType getBlockOpType(Block block, int x, int y, int z,
                                       int minX, int minY, int minZ,
                                       int maxX, int maxY, int maxZ,
                                       FillMode mode, Material replaceMaterial) {
        switch (mode) {
            case KEEP:
                if (block.getType() == Material.AIR) {
                    return new BlockOpType(block.getType(), false);
                }
                return null;

            case OUTLINE:
                boolean isEdge = x == minX || x == maxX || y == minY || y == maxY || z == minZ || z == maxZ;
                if (isEdge) {
                    return new BlockOpType(block.getType(), false);
                }
                return null;

            case HOLLOW:
                boolean isHollowEdge = x == minX || x == maxX || y == minY || y == maxY || z == minZ || z == maxZ;
                if (isHollowEdge) {
                    return new BlockOpType(block.getType(), false);
                } else if (block.getType() != Material.AIR) {
                    return new BlockOpType(Material.AIR, false);
                }
                return null;

            case REPLACE:
                if (replaceMaterial != null) {
                    if (block.getType() == replaceMaterial) {
                        return new BlockOpType(block.getType(), false);
                    }
                    return null;
                }
                return new BlockOpType(block.getType(), false);

            case DESTROY:
                return new BlockOpType(block.getType(), true);

            default:
                return new BlockOpType(block.getType(), false);
        }
    }

    /**
     * 分批次异步执行填充操作
     */
    private void executeBatched(CommandSender sender, World world, List<BlockPos> positions, 
                                int batchIndex, FillMode mode, Material material, Material replaceMaterial) {
        int start = batchIndex * BATCH_SIZE;
        int end = Math.min(start + BATCH_SIZE, positions.size());
        
        if (start >= positions.size()) {
            // 所有批次完成
            int totalCount = positions.size();
            if (mode == FillMode.REPLACE && replaceMaterial != null) {
                sender.sendMessage("§a填充完成！已替换 §f" + totalCount + " §a个方块为 §f" + material.name().toLowerCase());
            } else {
                sender.sendMessage("§a填充完成！已处理 §f" + totalCount + " §a个方块");
            }
            return;
        }

        // 执行当前批次
        int processed = 0;
        for (int i = start; i < end; i++) {
            BlockPos pos = positions.get(i);
            Block block = world.getBlockAt(pos.x, pos.y, pos.z);
            if (pos.destroy) {
                if (block.getType() != Material.AIR) {
                    block.breakNaturally();
                }
            }
            block.setType(material);
            processed++;
        }

        // 如果不是最后一批，延迟执行下一批
        if (end < positions.size()) {
            if (batchIndex == 0) {
                sender.sendMessage("§7第 §f1 §7批次完成 (§f" + processed + " §7个方块)，继续执行中...");
            }
            
            if (plugin.isFolia()) {
                // Folia 环境：在当前玩家的区域调度下一批，或使用 GlobalRegionScheduler
                // 由于填充可能跨多个区域，我们使用一个简单的方法：
                // 在命令执行者的当前位置的区域调度下一批
                if (sender instanceof Player) {
                    Player player = (Player) sender;
                    player.getScheduler().runDelayed(plugin, (t) -> {
                        executeBatched(sender, world, positions, batchIndex + 1, mode, material, replaceMaterial);
                    }, null, BATCH_DELAY);
                } else {
                    // 控制台执行时使用 GlobalRegionScheduler
                    Bukkit.getGlobalRegionScheduler().runDelayed(plugin, (t) -> {
                        executeBatched(sender, world, positions, batchIndex + 1, mode, material, replaceMaterial);
                    }, BATCH_DELAY);
                }
            } else {
                // 普通 Bukkit 环境
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    executeBatched(sender, world, positions, batchIndex + 1, mode, material, replaceMaterial);
                }, BATCH_DELAY);
            }
        } else {
            // 最后一批完成
            int totalCount = positions.size();
            if (mode == FillMode.REPLACE && replaceMaterial != null) {
                sender.sendMessage("§a填充完成！已替换 §f" + totalCount + " §a个方块为 §f" + material.name().toLowerCase());
            } else {
                sender.sendMessage("§a填充完成！已处理 §f" + totalCount + " §a个方块");
            }
        }
    }

    /**
     * 方块坐标记录（只存储坐标，不存储 Block 对象）
     */
    private static class BlockPos {
        final int x, y, z;
        final Material originalMaterial;
        final boolean destroy;

        BlockPos(int x, int y, int z, Material originalMaterial, boolean destroy) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.originalMaterial = originalMaterial;
            this.destroy = destroy;
        }
    }

    /**
     * 方块操作类型
     */
    private static class BlockOpType {
        final Material targetMaterial;
        final boolean destroy;

        BlockOpType(Material targetMaterial, boolean destroy) {
            this.targetMaterial = targetMaterial;
            this.destroy = destroy;
        }
    }

    /**
     * 解析坐标位置
     */
    private Location parseLocation(CommandSender sender, String xStr, String yStr, String zStr) {
        double x, y, z;
        World world = null;

        if (sender instanceof Player) {
            Player player = (Player) sender;
            Location playerLoc = player.getLocation();
            world = playerLoc.getWorld();

            x = parseCoordinate(xStr, playerLoc.getX());
            y = parseCoordinate(yStr, playerLoc.getY());
            z = parseCoordinate(zStr, playerLoc.getZ());
        } else {
            // 控制台发送者需要绝对坐标
            try {
                x = Double.parseDouble(xStr);
                y = Double.parseDouble(yStr);
                z = Double.parseDouble(zStr);
            } catch (NumberFormatException e) {
                return null;
            }
            // 控制台执行时使用默认世界
            world = Bukkit.getWorlds().get(0);
        }

        return new Location(world, x, y, z);
    }

    /**
     * 解析单个坐标值（支持相对坐标 ~）
     */
    private double parseCoordinate(String coord, double relativeTo) {
        if (coord.startsWith("~")) {
            if (coord.length() == 1) {
                return relativeTo;
            } else {
                return relativeTo + Double.parseDouble(coord.substring(1));
            }
        }
        return Double.parseDouble(coord);
    }

    /**
     * 解析方块材质
     */
    private Material parseMaterial(String name) {
        // 尝试直接解析
        Material material = Material.matchMaterial(name);
        if (material != null) {
            return material;
        }

        // 尝试添加 minecraft: 前缀
        material = Material.matchMaterial("minecraft:" + name);
        if (material != null) {
            return material;
        }

        // 尝试大写形式
        material = Material.matchMaterial(name.toUpperCase());
        if (material != null) {
            return material;
        }

        return null;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("orcak.admin.fill")) {
            return new ArrayList<>();
        }

        if (args.length >= 1 && args.length <= 6) {
            // 坐标补全 - 提供 ~
            List<String> completions = new ArrayList<>();
            completions.add("~");
            if (sender instanceof Player) {
                Player player = (Player) sender;
                Location loc = player.getLocation();
                switch (args.length) {
                    case 1:
                    case 4:
                        completions.add(String.valueOf(loc.getBlockX()));
                        break;
                    case 2:
                    case 5:
                        completions.add(String.valueOf(loc.getBlockY()));
                        break;
                    case 3:
                    case 6:
                        completions.add(String.valueOf(loc.getBlockZ()));
                        break;
                }
            }
            return completions.stream()
                    .filter(s -> s.startsWith(args[args.length - 1]))
                    .collect(Collectors.toList());
        } else if (args.length == 7) {
            // 方块类型补全
            String partial = args[6].toLowerCase();
            return Arrays.stream(Material.values())
                    .filter(Material::isBlock)
                    .map(m -> m.name().toLowerCase())
                    .filter(name -> name.startsWith(partial))
                    .limit(20)
                    .collect(Collectors.toList());
        } else if (args.length == 8) {
            // 模式补全
            List<String> modes = new ArrayList<>();
            modes.add("replace");
            modes.add("outline");
            modes.add("hollow");
            modes.add("destroy");
            modes.add("keep");
            return modes.stream()
                    .filter(m -> m.startsWith(args[7].toLowerCase()))
                    .collect(Collectors.toList());
        } else if (args.length == 9 && args[7].equalsIgnoreCase("replace")) {
            // 替换方块类型补全
            String partial = args[8].toLowerCase();
            return Arrays.stream(Material.values())
                    .filter(Material::isBlock)
                    .map(m -> m.name().toLowerCase())
                    .filter(name -> name.startsWith(partial))
                    .limit(20)
                    .collect(Collectors.toList());
        }

        return new ArrayList<>();
    }

    /**
     * 填充模式枚举
     */
    private enum FillMode {
        REPLACE,   // 替换所有方块（默认）
        OUTLINE,   // 只填充外边框
        HOLLOW,    // 填充外边框，内部挖空
        DESTROY,   // 破坏原有方块并替换
        KEEP       // 只替换空气方块
    }
}
