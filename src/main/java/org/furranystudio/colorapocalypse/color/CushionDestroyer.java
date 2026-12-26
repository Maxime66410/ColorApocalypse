/**
 * File: CushionDestroyer.java
 * Author: Maxime66410
 * Created: 2026-12-26
 * Last Modified: 2026-12-26
 */
package org.furranystudio.colorapocalypse.color;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.Cushion;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import org.furranystudio.colorapocalypse.Config;

import java.util.ArrayList;
import java.util.List;

// Discards placed cushions of the eliminated color. They're entities, but follow the same radius as blocks.
public final class CushionDestroyer {

    private CushionDestroyer() {
    }

    public static int destroy(DyeColor color, MinecraftServer server) {
        int radius = Config.DESTRUCTION_RADIUS.get();
        int destroyed = 0;

        for (ServerLevel level : server.getAllLevels()) {
            List<Cushion> toDestroy = new ArrayList<>();
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof Cushion cushion && cushion.getColor() == color
                    && isNearPlayer(cushion, level, radius)) {
                    toDestroy.add(cushion);
                }
            }
            for (Cushion cushion : toDestroy) {
                cushion.discard();
            }
            destroyed += toDestroy.size();
        }

        return destroyed;
    }

    private static boolean isNearPlayer(Cushion cushion, ServerLevel level, int radius) {
        ChunkPos pos = ChunkPos.containing(cushion.blockPosition());
        for (ServerPlayer player : level.players()) {
            ChunkPos center = ChunkPos.containing(player.blockPosition());
            if (Math.abs(pos.x() - center.x()) <= radius && Math.abs(pos.z() - center.z()) <= radius) {
                return true;
            }
        }
        return false;
    }
}
