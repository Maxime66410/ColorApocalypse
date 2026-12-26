/**
 * File: ItemColorResolver.java
 * Author: Maxime66410
 * Created: 2026-08-24
 * Last Modified: 2026-12-26
 */
package org.furranystudio.colorapocalypse.color;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;

import java.util.Map;
import java.util.Set;

/**
 * Resolves the DyeColors an item "belongs to", if any. {@code item_colors.json} wins first then block items (wool, concrete, dyed banners...) fall back to their block's resolved colors ({@link ColorBlockRegistry}).
 * Then plain items fall back to a color name found in their own id (dyes: "red_dye" -> RED), then tools/armor/ingots fall back to their material (iron/gold/diamond/netherite/copper/leather/chainmail/stone/wood, etc "iron_pickaxe" and "raw_iron" both -> LIGHT_GRAY).
 * Anything else has no color.
 */
public final class ItemColorResolver {

    private static final ItemColorOverrides OVERRIDES = ItemColorOverrides.load();

    private static final Map<String, DyeColor> MATERIAL_COLORS = Map.ofEntries(
        Map.entry("wooden", DyeColor.BROWN),
        Map.entry("leather", DyeColor.BROWN),
        Map.entry("stone", DyeColor.GRAY),
        Map.entry("chainmail", DyeColor.LIGHT_GRAY),
        Map.entry("iron", DyeColor.LIGHT_GRAY),
        Map.entry("gold", DyeColor.YELLOW),
        Map.entry("golden", DyeColor.YELLOW),
        Map.entry("diamond", DyeColor.LIGHT_BLUE),
        Map.entry("netherite", DyeColor.BLACK),
        Map.entry("copper", DyeColor.ORANGE)
    );

    private ItemColorResolver() {
    }

    public static Set<DyeColor> resolve(Item item) {
        String itemId = String.valueOf(BuiltInRegistries.ITEM.getKey(item));

        Set<DyeColor> overrides = OVERRIDES.get(itemId);
        if (!overrides.isEmpty()) {
            return overrides;
        }

        if (item instanceof BlockItem blockItem) {
            Set<DyeColor> blockColors = ColorBlockRegistry.getColorsFor(blockItem.getBlock());
            if (!blockColors.isEmpty()) {
                return blockColors;
            }
        }

        int colonIndex = itemId.indexOf(':');
        String path = colonIndex >= 0 ? itemId.substring(colonIndex + 1) : itemId;

        DyeColor nameColor = DyeColorNames.firstMatch(path);
        if (nameColor != null) {
            return Set.of(nameColor);
        }

        for (String token : path.split("_")) {
            DyeColor materialColor = MATERIAL_COLORS.get(token);
            if (materialColor != null) {
                return Set.of(materialColor);
            }
        }
        return Set.of();
    }
}
