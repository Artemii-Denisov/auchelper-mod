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
        
        // Simple Render for Passive Mode (Pinned)
        // Background
        DrawableHelper.fill(matrices, state.x, state.y, state.x + state.width, state.y + state.height, 0x991E293B); // Higher transparency
        
        // Header
        DrawableHelper.fill(matrices, state.x, state.y, state.x + state.width, state.y + 25, 0xAA0F172A);
        textRenderer.draw(matrices, new LiteralText("AucHelper Pro (Pinned)"), state.x + 10, state.y + 8, 0xFFFFFF);
        
        // Content Preview
        textRenderer.draw(matrices, new LiteralText("Price: " + state.pricePerItemInput), state.x + 10, state.y + 45, 0xCCCCCC);
        textRenderer.draw(matrices, new LiteralText("Qty: " + state.quantityPerItemInput), state.x + 10, state.y + 75, 0xCCCCCC);
        
        long result = state.getResultPrice();
        String resultText = "Total: " + String.format("%,d", result);
        // Using drawWithShadow or simple draw. 1.16.5 signature is (matrices, text, x, y, color)
        textRenderer.drawWithShadow(matrices, new LiteralText(resultText), state.x + 10, state.y + 110, 0x4ADE80);
    }
}