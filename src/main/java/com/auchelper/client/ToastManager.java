package com.auchelper.client;

import com.auchelper.util.TextHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

public class ToastManager {
    private static ToastManager instance;
    private String message;
    private long showTime;
    private int color;

    public static ToastManager getInstance() {
        if (instance == null) instance = new ToastManager();
        return instance;
    }

    public void show(String msg, int color) {
        this.message = msg;
        this.color = color;
        this.showTime = System.currentTimeMillis();
    }

    public void render(DrawContext context) {
        if (message == null) return;
        long time = System.currentTimeMillis() - showTime;
        if (time > 2000) { message = null; return; }

        int alpha = 255;
        if (time < 200) alpha = (int) ((time / 200.0) * 255);
        if (time > 1500) alpha = (int) ((1.0 - (time - 1500) / 500.0) * 255);
        if (alpha < 10) return;

        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer tr = client.textRenderer;
        int screenW = client.getWindow().getScaledWidth();

        int w = tr.getWidth(message) + 20;
        int h = 20;
        int x = (screenW - w) / 2;
        int y = 5; // Top centered

        int bg = (alpha << 24) | (color & 0x00FFFFFF);
        int border = (alpha << 24) | 0xFFFFFF;
        int textCol = (alpha << 24) | 0xFFFFFF;

        context.fill(x, y, x + w, y + h, bg);
        // Thin border
        context.fill(x, y, x + w, y + 1, border);
        context.fill(x, y + h - 1, x + w, y + h, border);
        context.fill(x, y, x + 1, y + h, border);
        context.fill(x + w - 1, y, x + w, y + h, border);

        context.drawText(tr, TextHelper.literal(message), x + 10, y + 6, textCol, false);
    }
}
