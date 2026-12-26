/**
 * File: ItemColorOverrides.java
 * Author: Maxime66410
 * Created: 2026-08-23
 * Last Modified: 2026-12-26
 */
package org.furranystudio.colorapocalypse.color;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.world.item.DyeColor;
import org.furranystudio.colorapocalypse.Colorapocalypse;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Loads {@code item_colors.json}, the hand-curated color assignments for items with no color otherwise detected. */
public final class ItemColorOverrides {

    private static final String RESOURCE_PATH = "/assets/colorapocalypse/config/item_colors.json";
    private static final Pattern BLOCK_COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);

    private final Map<String, Set<DyeColor>> colorsByItemId;

    private ItemColorOverrides(Map<String, Set<DyeColor>> colorsByItemId) {
        this.colorsByItemId = colorsByItemId;
    }

    public static ItemColorOverrides load() {
        Map<String, Set<DyeColor>> byItemId = new HashMap<>();

        try (InputStream stream = openResource()) {
            if (stream == null) {
                Colorapocalypse.LOGGER.warn("[ColorApocalypse] {} not found, no manually-assigned item colors.", RESOURCE_PATH);
                return new ItemColorOverrides(byItemId);
            }

            String json = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            json = BLOCK_COMMENT.matcher(json).replaceAll("");

            Gson gson = new Gson();
            Map<String, List<String>> raw = gson.fromJson(json, new TypeToken<Map<String, List<String>>>() {}.getType());

            for (Map.Entry<String, List<String>> entry : raw.entrySet()) {
                DyeColor color = parseDyeColor(entry.getKey());
                if (color == null) {
                    Colorapocalypse.LOGGER.warn("[ColorApocalypse] Unknown color key '{}' in {}, ignoring.", entry.getKey(), RESOURCE_PATH);
                    continue;
                }
                for (String itemId : entry.getValue()) {
                    byItemId.computeIfAbsent(itemId, id -> new LinkedHashSet<>()).add(color);
                }
            }
        } catch (Exception e) {
            Colorapocalypse.LOGGER.error("[ColorApocalypse] Failed to load {}, no manually-assigned item colors.", RESOURCE_PATH, e);
            return new ItemColorOverrides(new HashMap<>());
        }

        return new ItemColorOverrides(byItemId);
    }

    public Set<DyeColor> get(String itemId) {
        return colorsByItemId.getOrDefault(itemId, Set.of());
    }

    private static InputStream openResource() {
        return ItemColorOverrides.class.getResourceAsStream(RESOURCE_PATH);
    }

    private static DyeColor parseDyeColor(String name) {
        for (DyeColor color : DyeColor.values()) {
            if (color.getName().equals(name)) {
                return color;
            }
        }
        return null;
    }
}
