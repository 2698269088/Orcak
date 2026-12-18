package top.mcocet.orcak.util;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.scheduler.BukkitTask;
import top.mcocet.orcak.Orcak;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

/**
 * 区块分批扫描器：把原本每周期一次性遍历所有已加载区块的工作拆分到多个 tick 执行，
 * 避免单 tick 卡顿以及 Folia 下瞬时提交大量区域任务。
 */
public class ChunkBatchScanner {

    private static final class ChunkPos {
        private final World world;
        private final int x;
        private final int z;

        private ChunkPos(World world, int x, int z) {
            this.world = world;
            this.x = x;
            this.z = z;
        }
    }

    private final Orcak plugin;
    private final BooleanSupplier enabled;
    private final IntSupplier intervalSupplier;
    private final Consumer<Chunk> chunkConsumer;

    private Object task;
    private List<ChunkPos> positions = Collections.emptyList();
    private int cursor;
    private int batchSize = 1;
    private int ticksUntilRefresh;

    public ChunkBatchScanner(Orcak plugin, BooleanSupplier enabled, IntSupplier intervalSupplier,
                             Consumer<Chunk> chunkConsumer) {
        this.plugin = plugin;
        this.enabled = enabled;
        this.intervalSupplier = intervalSupplier;
        this.chunkConsumer = chunkConsumer;
    }

    public synchronized void start() {
        cancelTask();
        positions = Collections.emptyList();
        cursor = 0;
        ticksUntilRefresh = 0;

        if (plugin.isFolia()) {
            task = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, scheduledTask -> tick(), 1L, 1L);
        } else {
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        }
    }

    public synchronized void stop() {
        cancelTask();
        positions = Collections.emptyList();
        ticksUntilRefresh = 0;
    }

    private void cancelTask() {
        Object current = task;
        task = null;
        if (current instanceof BukkitTask) {
            ((BukkitTask) current).cancel();
        } else if (current instanceof io.papermc.paper.threadedregions.scheduler.ScheduledTask) {
            ((io.papermc.paper.threadedregions.scheduler.ScheduledTask) current).cancel();
        }
    }

    private synchronized void tick() {
        if (!enabled.getAsBoolean()) {
            return;
        }

        if (ticksUntilRefresh <= 0) {
            int interval = Math.max(1, intervalSupplier.getAsInt());
            positions = collectLoadedChunks();
            cursor = 0;
            batchSize = positions.isEmpty() ? 1 : Math.max(1, (positions.size() + interval - 1) / interval);
            ticksUntilRefresh = interval;
        }

        if (positions.isEmpty()) {
            return;
        }

        for (int i = 0; i < batchSize; i++) {
            ChunkPos pos = positions.get(cursor);
            cursor = (cursor + 1) % positions.size();
            if (plugin.isFolia()) {
                Bukkit.getRegionScheduler().execute(plugin, pos.world, pos.x, pos.z, () -> {
                    if (enabled.getAsBoolean() && pos.world.isChunkLoaded(pos.x, pos.z)) {
                        chunkConsumer.accept(pos.world.getChunkAt(pos.x, pos.z));
                    }
                });
            } else if (pos.world.isChunkLoaded(pos.x, pos.z)) {
                chunkConsumer.accept(pos.world.getChunkAt(pos.x, pos.z));
            }
        }
        ticksUntilRefresh--;
    }

    private List<ChunkPos> collectLoadedChunks() {
        List<ChunkPos> result = new ArrayList<>();
        for (World world : plugin.getServer().getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                result.add(new ChunkPos(world, chunk.getX(), chunk.getZ()));
            }
        }
        return result;
    }
}
