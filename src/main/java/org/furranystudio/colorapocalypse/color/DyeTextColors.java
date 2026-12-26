/**
 * File: DyeTextColors.java
 * Author: Maxime66410
 * Created: 2026-12-26
 * Last Modified: 2026-12-26
 */
package org.furranystudio.colorapocalypse.color;

import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.ColorCollection;

// Text color of each dye. Since 26.4 vanilla only keeps these in client code, and the server needs them too.
public final class DyeTextColors {

    private static final ColorCollection<Integer> COLORS = new ColorCollection<>(
        0xFFFFFF, // white
        0xFF681F, // orange
        0xFF00FF, // magenta
        0x9AC0CD, // light blue
        0xFFFF00, // yellow
        0xBFFF00, // lime
        0xFF69B4, // pink
        0x808080, // gray
        0xD3D3D3, // light gray
        0x00FFFF, // cyan
        0xA020F0, // purple
        0x0000FF, // blue
        0x8B4513, // brown
        0x00FF00, // green
        0xFF0000, // red
        0x000000  // black
    );

    private DyeTextColors() {
    }

    public static int get(DyeColor color) {
        return COLORS.pick(color);
    }
}
