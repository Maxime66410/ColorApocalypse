/**
 * File: DestructionQueue.java
 * Author: Maxime66410
 * Created: 2026-08-23
 * Last Modified: 2026-12-26
 */
package org.furranystudio.colorapocalypse.color;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.furranystudio.colorapocalypse.Colorapocalypse;
import org.furranystudio.colorapocalypse.Config;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Destroys the blocks of an eliminated color within {@link Config#DESTRUCTION_RADIUS} of each
 * online player, closest chunks first. Spread across ticks (time-budgeted, main thread only),
 * skips chunk sections without any target, and only updates the neighbors that survive.
 */
public final class DestructionQueue {

    private static final long TIME_BUDGET_NANOS = 8_000_000L; // 8ms/tick

    private static final Deque<PendingChunk> QUEUE = new ArrayDeque<>();
    // Every chunk of the current run, even once processed.
    private static final Set<PendingChunk> RUN_CHUNKS = new HashSet<>();
    private static final Direction[] DIRECTIONS = Direction.values();
    // Without KNOWN_SHAPE, vanilla updates all 6 neighbors of every destroyed block.
    private static final int DESTROY_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static Set<Block> targetBlocks = Set.of();

    private static PendingChunk currentChunk;
    private static LevelChunk currentLevelChunk;
    private static LevelChunkSection currentSection;
    private static int cursorSectionY;
    private static boolean sectionEntered;
    private static int cursorX;
    private static int cursorZ;

    // Only used for the end-of-run log.
    private static int blocksDestroyed;
    private static int ticksUsed;
    private static long nanosUsed;

    private DestructionQueue() {
    }

    public static boolean isActive() {
        return currentChunk != null || !QUEUE.isEmpty();
    }

    /**
     * Snapshots, for every online player across every dimension, the currently loaded chunks
     * within the configured radius, and queues them up for destruction over the next ticks.
     *
     * @return the number of chunks queued
     */
    public static int start(DyeColor color, MinecraftServer server) {
        targetBlocks = new HashSet<>(ColorBlockRegistry.getBlocksFor(color));

        QUEUE.clear();
        RUN_CHUNKS.clear();
        currentChunk = null;
        blocksDestroyed = 0;
        ticksUsed = 0;
        nanosUsed = 0;
        int radius = Config.DESTRUCTION_RADIUS.get();

        // chunk -> squared distance to the closest player
        Map<PendingChunk, Integer> distances = new HashMap<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (ServerPlayer player : level.players()) {
                ChunkPos center = ChunkPos.containing(player.blockPosition());
                ChunkPos.rangeClosed(center, radius).forEach(chunkPos -> {
                    if (level.hasChunk(chunkPos.x(), chunkPos.z())) {
                        int dx = chunkPos.x() - center.x();
                        int dz = chunkPos.z() - center.z();
                        distances.merge(new PendingChunk(level, chunkPos.x(), chunkPos.z()), dx * dx + dz * dz, Math::min);
                    }
                });
            }
        }

        distances.entrySet().stream()
            .sorted(Comparator.comparingInt(Map.Entry::getValue))
            .forEach(entry -> QUEUE.add(entry.getKey()));
        RUN_CHUNKS.addAll(distances.keySet());

        return QUEUE.size();
    }

    // Called every server tick by each loader's bootstrap.
    public static void tick() {
        if (!isActive()) {
            return;
        }

        if (currentChunk != null && !currentChunk.level().hasChunk(currentChunk.chunkX(), currentChunk.chunkZ())) {
            currentChunk = null; // unloaded between two ticks
        }

        long startTime = System.nanoTime();
        long deadline = startTime + TIME_BUDGET_NANOS;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos neighborPos = new BlockPos.MutableBlockPos();

        while (System.nanoTime() < deadline) {
            if (currentChunk == null) {
                if (!startNextChunk()) {
                    break; // queue empty, nothing left to do
                }
                continue;
            }

            if (!sectionEntered && !enterNextSection()) {
                continue; // chunk finished, or section skipped, loop back around
            }

            processColumn(pos, neighborPos);
            advanceColumnCursor();
        }

        ticksUsed++;
        nanosUsed += System.nanoTime() - startTime;

        if (!isActive()) {
            RUN_CHUNKS.clear();
            Colorapocalypse.LOGGER.info("[ColorApocalypse] Destruction complete: {} blocks in {} ticks ({} ms of work).",
                blocksDestroyed, ticksUsed, nanosUsed / 1_000_000);
        }
    }

    private static boolean startNextChunk() {
        currentChunk = QUEUE.poll();
        if (currentChunk == null) {
            return false;
        }
        sectionEntered = false;
        if (!currentChunk.level().hasChunk(currentChunk.chunkX(), currentChunk.chunkZ())) {
            currentChunk = null; // unloaded since the draw, don't load it back
            return true;
        }
        currentLevelChunk = currentChunk.level().getChunk(currentChunk.chunkX(), currentChunk.chunkZ());
        cursorSectionY = currentChunk.level().getMinSectionY();
        return true;
    }

    // True once positioned at a section worth scanning, false if skipped or chunk is done.
    private static boolean enterNextSection() {
        ServerLevel level = currentChunk.level();
        if (cursorSectionY > level.getMaxSectionY()) {
            currentChunk = null;
            currentLevelChunk = null;
            currentSection = null;
            return false;
        }

        LevelChunkSection section = currentLevelChunk.getSection(level.getSectionIndexFromSectionY(cursorSectionY));
        if (section.hasOnlyAir() || !section.maybeHas(state -> targetBlocks.contains(state.getBlock()))) {
            cursorSectionY++;
            return false;
        }

        currentSection = section;
        cursorX = 0;
        cursorZ = 0;
        sectionEntered = true;
        return true;
    }

    // Reads straight from the section, going through the level for every block is much slower.
    private static void processColumn(BlockPos.MutableBlockPos pos, BlockPos.MutableBlockPos neighborPos) {
        ServerLevel level = currentChunk.level();
        int x = (currentChunk.chunkX() << 4) + cursorX;
        int z = (currentChunk.chunkZ() << 4) + cursorZ;
        int baseY = cursorSectionY << 4;

        for (int y = 0; y < 16; y++) {
            BlockState state = currentSection.getBlockState(cursorX, y, cursorZ);
            if (state.isAir() || !targetBlocks.contains(state.getBlock())) {
                continue;
            }
            pos.set(x, baseY + y, z);
            if (level.setBlock(pos, Blocks.AIR.defaultBlockState(), DESTROY_FLAGS)) {
                blocksDestroyed++;
                updateSurvivingNeighbors(level, pos, neighborPos);
            }
        }
    }

    // Neighbors about to be destroyed too are skipped, which also keeps water from flowing back in.
    private static void updateSurvivingNeighbors(ServerLevel level, BlockPos pos, BlockPos.MutableBlockPos neighborPos) {
        for (Direction direction : DIRECTIONS) {
            neighborPos.setWithOffset(pos, direction);
            int chunkX = neighborPos.getX() >> 4;
            int chunkZ = neighborPos.getZ() >> 4;
            boolean sameChunk = chunkX == currentChunk.chunkX() && chunkZ == currentChunk.chunkZ();
            if (!sameChunk && !level.hasChunk(chunkX, chunkZ)) {
                continue;
            }

            BlockState neighbor = sameChunk ? currentLevelChunk.getBlockState(neighborPos) : level.getBlockState(neighborPos);
            if (neighbor.isAir()) {
                continue;
            }
            if (targetBlocks.contains(neighbor.getBlock())
                && (sameChunk || RUN_CHUNKS.contains(new PendingChunk(level, chunkX, chunkZ)))) {
                continue;
            }
            level.neighborShapeChanged(direction.getOpposite(), neighborPos, pos,
                Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS, Block.UPDATE_LIMIT - 1);
        }
    }

    private static void advanceColumnCursor() {
        cursorZ++;
        if (cursorZ < 16) {
            return;
        }
        cursorZ = 0;
        cursorX++;
        if (cursorX < 16) {
            return;
        }
        // section done, move on to the next one
        cursorSectionY++;
        sectionEntered = false;
    }

    private record PendingChunk(ServerLevel level, int chunkX, int chunkZ) {
    }
}
