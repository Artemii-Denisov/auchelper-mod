package com.auchelper.client;

import com.auchelper.util.TextHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import org.joml.Matrix3x2fStack;

public class CustomButton extends ButtonWidget {

    public enum Type { PRIMARY, SECONDARY, ICON, TRANSPARENT, DASHED }
    private final Type type;
    private int customColor = -1;
    private int customTextColor = -1;
    private ItemStack iconStack = null;
    private float contentScale = 1.0f;

    public CustomButton(int x, int y, int width, int height, String message, PressAction onPress, Type type) {
        super(x, y, width, height, TextHelper.literal(message), onPress, DEFAULT_NARRATION_SUPPLIER);
        this.type = type;
    }

    public void setCustomColor(int color) { this.customColor = color; }
    public void setCustomTextColor(int color) { this.customTextColor = color; }
    public void setIconStack(ItemStack stack) { this.iconStack = stack; }
    public void setContentScale(float scale) { this.contentScale = scale; }

    @Override
    protected void drawIcon(DrawContext context, int mouseX, int mouseY, float delta) {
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

        int x = getX();
        int y = getY();

        if (type == Type.DASHED) {
            renderDashedBorder(context, x, y, width, height, h ? 0xFF22C55E : 0x8022C55E);
        }

        context.fill(x, y, x + width, y + height, bg);

        // --- Icon Rendering ---
        if (iconStack != null && !iconStack.isEmpty()) {
            Matrix3x2fStack m = context.getMatrices();
            m.pushMatrix();
            m.translate(x, y);
            m.scale(contentScale, contentScale);
            int baseH = Math.round(height / contentScale);
            context.drawItem(iconStack, 2, (baseH - 16) / 2);
            String msg = getMessage().getString();
            if (!msg.isEmpty()) {
                context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, getMessage(), 20, (baseH - 8) / 2, txt);
            }
            m.popMatrix();
            return;
        }

        String msg = getMessage().getString();
        int cx = x + width / 2;
        int cy = y + height / 2;

        if (contentScale != 1.0f && !msg.equals("x") && !msg.equals("_") && !msg.equals("+") && !msg.equals("⚙") && !msg.equals("📋") && !msg.equals("✋") && !msg.equals("⚡")) {
            Matrix3x2fStack m = context.getMatrices();
            m.pushMatrix();
            m.translate(cx, cy);
            m.scale(contentScale, contentScale);
            context.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, getMessage(), 0, -4, txt);
            m.popMatrix();
            return;
        }

        if (msg.equals("x")) { // Close Icon
            drawCross(context, cx, cy, h ? 0xFFFF5555 : t.textLabel);
        } else if (msg.equals("_")) { // Minimize Icon
            context.fill(cx - 4, cy + 2, cx + 4, cy + 3, h ? t.accentBlue : t.textLabel);
        } else if (msg.equals("+")) { // Plus/Expand Icon
            int c = h ? t.accentBlue : t.textLabel;
            context.fill(cx - 4, cy, cx + 4, cy + 1, c); // Horz
            context.fill(cx, cy - 4, cx + 1, cy + 4, c); // Vert
        } else if (msg.equals("⚙")) { // Settings (Gear)
            drawGear(context, cx, cy, h ? 0xFFEEEEEE : t.textLabel);
        } else if (msg.equals("📋")) { // List/Database
            drawListIcon(context, cx, cy, h ? 0xFFEEEEEE : t.textLabel);
        } else if (msg.equals("✋")) { // Hand Icon
            drawHand(context, cx, cy, h ? t.accentGold : t.textLabel);
        } else if (msg.equals("⚡")) { // Custom Binds (Lightning)
            drawBolt(context, cx, cy, h ? t.accentGold : t.textLabel);
        } else {
            context.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, getMessage(), cx, y + (height - 8) / 2, txt);
        }
    }

    private void renderDashedBorder(DrawContext context, int x, int y, int w, int h, int col) {
        int step = 4;
        for (int i = 0; i < w; i += step * 2) {
            context.fill(x + i, y, x + Math.min(i + step, w), y + 1, col);
            context.fill(x + i, y + h - 1, x + Math.min(i + step, w), y + h, col);
        }
        for (int i = 0; i < h; i += step * 2) {
            context.fill(x, y + i, x + 1, y + Math.min(i + step, h), col);
            context.fill(x + w - 1, y + i, x + w, y + Math.min(i + step, h), col);
        }
    }

    private void drawListIcon(DrawContext context, int x, int y, int col) {
        context.fill(x - 4, y - 5, x + 4, y + 5, col); // Paper
        context.fill(x - 2, y - 3, x + 2, y - 2, 0xFF0F172A); // Lines
        context.fill(x - 2, y, x + 2, y + 1, 0xFF0F172A);
        context.fill(x - 2, y + 3, x + 2, y + 4, 0xFF0F172A);
    }

    private void drawHand(DrawContext context, int x, int y, int col) {
        // Simple palm + fingers
        context.fill(x - 3, y - 1, x + 3, y + 4, col); // Palm
        context.fill(x - 3, y - 4, x - 2, y - 1, col); // Fingers
        context.fill(x - 1, y - 5, x, y - 1, col);
        context.fill(x + 1, y - 5, x + 2, y - 1, col);
        context.fill(x + 3, y - 3, x + 4, y, col);
    }

    private void drawCross(DrawContext context, int x, int y, int col) {
        // Simple X shape
        context.fill(x - 3, y - 3, x - 2, y - 2, col); context.fill(x - 2, y - 2, x - 1, y - 1, col); context.fill(x - 1, y - 1, x, y, col);
        context.fill(x, y, x + 1, y + 1, col); context.fill(x + 1, y + 1, x + 2, y + 2, col); context.fill(x + 2, y + 2, x + 3, y + 3, col);
        context.fill(x - 3, y + 2, x - 2, y + 3, col); context.fill(x - 2, y + 1, x - 1, y + 2, col);
        context.fill(x + 1, y - 2, x + 2, y - 1, col); context.fill(x + 2, y - 3, x + 3, y - 2, col);
    }

    private void drawGear(DrawContext context, int x, int y, int col) {
        // Simple square with hole
        context.fill(x - 3, y - 3, x + 3, y + 3, col);
        context.fill(x - 1, y - 1, x + 1, y + 1, 0xFF0F172A); // Hole (Window BG color)
    }

    private void drawBolt(DrawContext context, int x, int y, int col) {
        context.fill(x, y - 5, x + 3, y - 3, col);
        context.fill(x - 1, y - 3, x + 2, y - 1, col);
        context.fill(x - 3, y - 1, x + 3, y + 1, col);
        context.fill(x - 1, y + 1, x + 2, y + 3, col);
        context.fill(x - 2, y + 3, x + 1, y + 5, col);
    }
}
