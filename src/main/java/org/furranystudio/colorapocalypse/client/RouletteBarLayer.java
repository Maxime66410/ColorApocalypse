/**
 * File: RouletteBarLayer.java
 * Author: Maxime66410
 * Created: 2026-08-23
 * Last Modified: 2026-12-26
 */
package org.furranystudio.colorapocalypse.client;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import org.furranystudio.colorapocalypse.color.DyeTextColors;

// Recolors the vanilla XP bar (same sprites, tinted) to show the roulette while it's active.
// draw() is loader-agnostic (GuiGraphicsExtractor is a vanilla type); each
// loader's bootstrap hooks it into its own HUD overlay system, gated on isSpinning().
public final class RouletteBarLayer {

    private static final Identifier BAR_BACKGROUND = Identifier.withDefaultNamespace("hud/experience_bar_background");
    private static final Identifier BAR_PROGRESS = Identifier.withDefaultNamespace("hud/experience_bar_progress");
    private static final int WIDTH = 182;
    private static final int HEIGHT = 5;
    private static final int MARGIN_BOTTOM = 24;

    private RouletteBarLayer() {
    }

    public static void draw(GuiGraphicsExtractor graphics) {
        Window window = Minecraft.getInstance().getWindow();
        int left = (window.getGuiScaledWidth() - WIDTH) / 2;
        int top = window.getGuiScaledHeight() - MARGIN_BOTTOM - HEIGHT;
        DyeColor current = ClientRouletteState.getCurrentColor();
        int color = DyeTextColors.get(current) | 0xFF000000;

        graphics.blitSprite(GuiPipeline.TEXTURED, BAR_BACKGROUND, left, top, WIDTH, HEIGHT);
        graphics.blitSprite(GuiPipeline.TEXTURED, BAR_PROGRESS, WIDTH, HEIGHT, 0, 0, left, top, WIDTH, HEIGHT, color);

        Font font = Minecraft.getInstance().font;
        graphics.centeredText(font, Component.translatable("color.minecraft." + current.getName()),
            window.getGuiScaledWidth() / 2, top - 12, color);
    }
}
