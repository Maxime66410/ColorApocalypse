/**
 * File: ColorBlockRegistry.java
 * Author: Maxime66410
 * Created: 2026-08-23
 * Last Modified: 2026-12-26
 */
package org.furranystudio.colorapocalypse.color;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.MapColor;
import org.furranystudio.colorapocalypse.Colorapocalypse;
import org.furranystudio.colorapocalypse.Platform;

import java.awt.Color;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Buckets every block into one or more {@link DyeColor}s. {@code block_colors.json} wins when it lists a
 * block, otherwise falls back to a {@link MapColor}-based guess. Writes a report of new/divergent
 * blocks so the JSON can be kept up to date.
 */
public final class ColorBlockRegistry {

    private static final Path REPORT_PATH = Platform.getGameDir()
        .resolve("colorapocalypse").resolve("cache").resolve("block_color_report.txt");

    private static final Map<DyeColor, List<Block>> BLOCKS_BY_COLOR = new EnumMap<>(DyeColor.class);
    private static final Map<Block, Set<DyeColor>> COLORS_BY_BLOCK = new LinkedHashMap<>();

    private ColorBlockRegistry() {
    }

    public static void build() {
        for (DyeColor color : DyeColor.values()) {
            BLOCKS_BY_COLOR.put(color, new ArrayList<>());
        }

        BlockColorOverrides overrides = BlockColorOverrides.load();

        Map<String, DyeColor> newBlocks = new TreeMap<>();
        Map<String, String> divergences = new TreeMap<>();

        for (Block block : BuiltInRegistries.BLOCK) {
            // null for blocks without a map color (buttons, glass panes...), only the JSON can color those
            DyeColor guessed = guessColor(block);
            String blockId = String.valueOf(BuiltInRegistries.BLOCK.getKey(block));

            Set<DyeColor> colors = overrides.get(blockId);
            if (colors.isEmpty()) {
                if (guessed == null) {
                    continue;
                }
                newBlocks.put(blockId, guessed);
                colors = Set.of(guessed);
            } else if (guessed != null && !colors.contains(guessed)) {
                String names = colors.stream().map(DyeColor::getName).collect(Collectors.joining("+"));
                divergences.put(blockId, "json=" + names + ", guess=" + guessed.getName());
            }
            for (DyeColor color : colors) {
                BLOCKS_BY_COLOR.get(color).add(block);
            }
            COLORS_BY_BLOCK.put(block, colors);
        }

        writeReport(newBlocks, divergences);
    }

    public static List<Block> getBlocksFor(DyeColor color) {
        return BLOCKS_BY_COLOR.getOrDefault(color, List.of());
    }

    public static Set<DyeColor> getColorsFor(Block block) {
        return COLORS_BY_BLOCK.getOrDefault(block, Set.of());
    }

    public static Map<DyeColor, List<Block>> getAll() {
        return BLOCKS_BY_COLOR;
    }

    private static void writeReport(Map<String, DyeColor> newBlocks, Map<String, String> divergences) {
        StringBuilder report = new StringBuilder();
        report.append("ColorApocalypse block color report\n");
        report.append("Edit src/main/resources/assets/colorapocalypse/config/block_colors.json to fix any of this.\n\n");

        report.append("New blocks (not in block_colors.json, using MapColor guess): ").append(newBlocks.size()).append('\n');
        for (Map.Entry<String, DyeColor> entry : newBlocks.entrySet()) {
            report.append(" - ").append(entry.getKey()).append(" -> ").append(entry.getValue().getName()).append('\n');
        }

        report.append("\nDivergences (block_colors.json vs MapColor guess differ): ").append(divergences.size()).append('\n');
        for (Map.Entry<String, String> entry : divergences.entrySet()) {
            report.append(" - ").append(entry.getKey()).append(" : ").append(entry.getValue()).append('\n');
        }

        try {
            Files.createDirectories(REPORT_PATH.getParent());
            Files.writeString(REPORT_PATH, report.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Colorapocalypse.LOGGER.error("[ColorApocalypse] Failed to write {}", REPORT_PATH, e);
        }

        if (!newBlocks.isEmpty() || !divergences.isEmpty()) {
            Colorapocalypse.LOGGER.warn("[ColorApocalypse] {} new block(s) and {} divergence(s) vs block_colors.json, see {}",
                newBlocks.size(), divergences.size(), REPORT_PATH);
        }
    }

    private static DyeColor guessColor(Block block) {
        MapColor mapColor = resolveMapColor(block);
        return mapColor == null || mapColor == MapColor.NONE ? null : closestDyeColor(mapColor);
    }

    private static MapColor resolveMapColor(Block block) {
        try {
            return block.defaultBlockState().getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        } catch (Exception e) {
            // some blocks need real level/neighbor data for this, just skip them
            return null;
        }
    }

    // weighting hue by saturation keeps grays away from saturated colors, and dark
    // colors (foliage) away from black
    private static final double HUE_WEIGHT = 6.0;
    private static final double SATURATION_WEIGHT = 0.5;
    private static final double VALUE_WEIGHT = 0.5;

    private static DyeColor closestDyeColor(MapColor mapColor) {
        float[] targetHsv = toHsv(mapColor.calculateARGBColor(MapColor.Brightness.NORMAL));

        DyeColor best = DyeColor.WHITE;
        double bestDistance = Double.MAX_VALUE;
        for (DyeColor color : DyeColor.values()) {
            float[] candidateHsv = toHsv(MapColor.DYE_TO_DEFAULT_COLOR.pick(color).calculateARGBColor(MapColor.Brightness.NORMAL));
            double distance = hsvDistanceSquared(targetHsv, candidateHsv);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = color;
            }
        }
        return best;
    }

    private static float[] toHsv(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return Color.RGBtoHSB(r, g, b, null);
    }

    private static double hsvDistanceSquared(float[] hsv1, float[] hsv2) {
        float hue1 = hsv1[0] * 360f;
        float hue2 = hsv2[0] * 360f;
        float saturation1 = hsv1[1];
        float saturation2 = hsv2[1];
        float value1 = hsv1[2];
        float value2 = hsv2[2];

        float hueDiff = Math.abs(hue1 - hue2);
        if (hueDiff > 180f) {
            hueDiff = 360f - hueDiff;
        }
        float normalizedHueDiff = hueDiff / 180f;
        float hueWeightFactor = (saturation1 + saturation2) / 2f;
        double weightedHueDiff = normalizedHueDiff * hueWeightFactor;

        double saturationDiff = saturation1 - saturation2;
        double valueDiff = value1 - value2;

        return HUE_WEIGHT * weightedHueDiff * weightedHueDiff
            + SATURATION_WEIGHT * saturationDiff * saturationDiff
            + VALUE_WEIGHT * valueDiff * valueDiff;
    }
}
