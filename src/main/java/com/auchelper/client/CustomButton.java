package com.auchelper.client;

import com.auchelper.util.TextHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.math.MatrixStack;

public class CustomButton extends ButtonWidget {
    
    public enum Type { PRIMARY, SECONDARY, ICON, TRANSPARENT, DASHED }
    private Type type;
    private int customColor = -1;
    private int customTextColor = -1;

    public CustomButton(int x, int y, int width, int height, String message, PressAction onPress, Type type) {
        super(x, y, width, height, TextHelper.literal(message), onPress);
        this.type = type;
    }
    
    public void setCustomColor(int color) { this.customColor = color; }
    public void setCustomTextColor(int color) { this.customTextColor = color; }

    @Override
    public void renderButton(MatrixStack m, int mx, int my, float d) {
        if (!this.visible) return;
        Theme t = Theme.DARK;
        boolean h = isHovered();
        
        int bg = 0;
        int txt = t.textPrimary;
        
        if (customColor != -1) bg = customColor;
        else switch (type) {
            case PRIMARY: bg = h ? t.btnPrimaryHover : t.btnPrimary; txt = 0xFFFFFFFF; break;
            case SECONDARY: bg = h ? t.btnSecondaryHover : t.btnSecondary; txt = t.textPrimary; break;
            case DASHED: bg = h ? 0x4022C55E : 0x00000000; txt = h ? 0xFFFFFFFF : 0xFF22C55E; break;
            case ICON: case TRANSPARENT: bg = h ? 0x20FFFFFF : 0x00000000; break;
        }
        
        if (customTextColor != -1) txt = customTextColor;
        
        if (type == Type.DASHED) {
            renderDashedBorder(m, x, y, width, height, h ? 0xFF22C55E : 0x8022C55E);
        }
        
        fill(m, x, y, x+width, y+height, bg);
        
        // --- Icon Rendering ---
        String msg = getMessage().getString();
        int cx = x + width/2;
        int cy = y + height/2;
        
        if (msg.equals("x")) { // Close Icon
            drawCross(m, cx, cy, h ? 0xFFFF5555 : t.textLabel);
        } else if (msg.equals("_")) { // Minimize Icon
            fill(m, cx-4, cy+2, cx+4, cy+3, h ? t.accentBlue : t.textLabel);
        } else if (msg.equals("+")) { // Plus/Expand Icon
            int c = h ? t.accentBlue : t.textLabel;
            fill(m, cx-4, cy, cx+4, cy+1, c); // Horz
            fill(m, cx, cy-4, cx+1, cy+4, c); // Vert
        } else if (msg.equals("⚙")) { // Settings (Gear)
            drawGear(m, cx, cy, h ? 0xFFEEEEEE : t.textLabel);
        } else if (msg.equals("📋")) { // List/Database
            drawListIcon(m, cx, cy, h ? 0xFFEEEEEE : t.textLabel);
        } else if (msg.equals("✋")) { // Hand Icon
            drawHand(m, cx, cy, h ? t.accentGold : t.textLabel);
        } else {
            drawCenteredText(m, MinecraftClient.getInstance().textRenderer, getMessage(), cx, y + (height-8)/2, txt);
        }
    }
    
    private void renderDashedBorder(MatrixStack m, int x, int y, int w, int h, int col) {
        int step = 4;
        for (int i = 0; i < w; i += step * 2) {
            fill(m, x + i, y, x + Math.min(i + step, w), y + 1, col);
            fill(m, x + i, y + h - 1, x + Math.min(i + step, w), y + h, col);
        }
        for (int i = 0; i < h; i += step * 2) {
            fill(m, x, y + i, x + 1, y + Math.min(i + step, h), col);
            fill(m, x + w - 1, y + i, x + w, y + Math.min(i + step, h), col);
        }
    }

    private void drawListIcon(MatrixStack m, int x, int y, int col) {
        fill(m, x-4, y-5, x+4, y+5, col); // Paper
        fill(m, x-2, y-3, x+2, y-2, 0xFF0F172A); // Lines
        fill(m, x-2, y, x+2, y+1, 0xFF0F172A);
        fill(m, x-2, y+3, x+2, y+4, 0xFF0F172A);
    }

    private void drawHand(MatrixStack m, int x, int y, int col) {
        // Simple palm + fingers
        fill(m, x-3, y-1, x+3, y+4, col); // Palm
        fill(m, x-3, y-4, x-2, y-1, col); // Fingers
        fill(m, x-1, y-5, x, y-1, col);
        fill(m, x+1, y-5, x+2, y-1, col);
        fill(m, x+3, y-3, x+4, y, col);
    }
    
    private void drawCross(MatrixStack m, int x, int y, int col) {
        // Simple X shape
        // \
        fill(m, x-3, y-3, x-2, y-2, col); fill(m, x-2, y-2, x-1, y-1, col); fill(m, x-1, y-1, x, y, col);
        fill(m, x, y, x+1, y+1, col); fill(m, x+1, y+1, x+2, y+2, col); fill(m, x+2, y+2, x+3, y+3, col);
        // /
        fill(m, x-3, y+2, x-2, y+3, col); fill(m, x-2, y+1, x-1, y+2, col);
        fill(m, x+1, y-2, x+2, y-1, col); fill(m, x+2, y-3, x+3, y-2, col);
    }
    
    private void drawGear(MatrixStack m, int x, int y, int col) {
        // Simple square with hole
        fill(m, x-3, y-3, x+3, y+3, col);
        fill(m, x-1, y-1, x+1, y+1, 0xFF0F172A); // Hole (Window BG color)
    }
}