package com.auchelper.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;

public class OverlayRenderer {

    public static void render(MatrixStack matrices, int x, int y, float delta) {
        ModState state = ModState.getInstance();
        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer textRenderer = client.textRenderer;
        Theme theme = Theme.DARK; // Hardcoded Dark Theme

        // Background
        int width = state.width;
        int height = state.isCollapsed ? 24 : state.height;
        
        // Window Body
        // Use default opacity of ~85% (0xD9 alpha)
        DrawableHelper.fill(matrices, state.x, state.y, state.x + width, state.y + height, theme.windowBackground);
        
        // Header
        DrawableHelper.fill(matrices, state.x, state.y, state.x + width, state.y + 24, theme.headerBackground);
        textRenderer.draw(matrices, new LiteralText("AucHelper Pro"), state.x + 8, state.y + 8, theme.textColor);
        
        // Header Buttons (Mockup for passive view)
        int iconSize = 16;
        int rightX = state.x + width - 4;
        textRenderer.draw(matrices, new LiteralText("x"), rightX - iconSize + 4, state.y + 8, theme.textColor);
        textRenderer.draw(matrices, new LiteralText("S"), rightX - iconSize * 2 - 2 + 4, state.y + 8, theme.textColor);
        textRenderer.draw(matrices, new LiteralText(state.isPinned ? "P" : "p"), rightX - iconSize * 3 - 4 + 4, state.y + 8, theme.textColor);
        textRenderer.draw(matrices, new LiteralText("_"), rightX - iconSize * 4 - 6 + 4, state.y + 8, theme.textColor);

        if (state.isCollapsed) {
             String res = "Итог: " + String.format("%,d", state.getSellPrice());
             textRenderer.draw(matrices, new LiteralText(res), state.x + 80, state.y + 8, theme.accentColor);
        } else {
             String res = "Итог: " + String.format("%,d", state.getSellPrice());
             textRenderer.drawWithShadow(matrices, new LiteralText(res), state.x + 10, state.y + 135, theme.accentColor);
             textRenderer.draw(matrices, new LiteralText("[Нажми Alt]"), state.x + 10, state.y + height - 20, theme.textSecondaryColor);
        }
    }
}