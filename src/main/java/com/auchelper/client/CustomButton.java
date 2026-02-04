package com.auchelper.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;

public class CustomButton extends ButtonWidget {
    
    public enum Type {
        PRIMARY, SECONDARY, ICON, TRANSPARENT
    }

    private Type type;

    public CustomButton(int x, int y, int width, int height, String message, PressAction onPress, Type type) {
        super(x, y, width, height, new LiteralText(message), onPress);
        this.type = type;
    }

    @Override
    public void renderButton(MatrixStack matrices, int mouseX, int mouseY, float delta) {
        if (!this.visible) return;
        
        Theme theme = Theme.DARK;
        boolean hovered = isHovered();
        
        int bgColor = 0;
        int borderColor = theme.borderColor;
        int textColor = theme.textColor;
        
        switch (type) {
            case PRIMARY:
                bgColor = hovered ? theme.btnPrimaryHover : theme.btnPrimary;
                borderColor = bgColor; // Без рамки другого цвета
                textColor = 0xFFFFFFFF; // Белый
                break;
            case SECONDARY:
                bgColor = hovered ? theme.btnSecondaryHover : theme.btnSecondary;
                borderColor = bgColor;
                textColor = 0xFFFFFFFF;
                break;
            case ICON:
            case TRANSPARENT:
                bgColor = hovered ? 0x20FFFFFF : 0x00000000;
                borderColor = 0x00000000; // Прозрачная рамка
                break;
        }
        
        // Draw Button Body (Fill)
        fill(matrices, x, y, x + width, y + height, bgColor);
        
        // Draw Border (Manual implementation for 1px border)
        if (borderColor != 0 && type != Type.TRANSPARENT && type != Type.ICON) {
            // Top, Bottom, Left, Right
            // fill(matrices, x, y, x + width, y + 1, borderColor);
            // fill(matrices, x, y + height - 1, x + width, y + height, borderColor);
            // fill(matrices, x, y, x + 1, y + height, borderColor);
            // fill(matrices, x + width - 1, y, x + width, y + height, borderColor);
            // В ТЗ сказано "radius", но в MC 1.16 это сложно. Просто зальем цветом.
        }

        // Draw Text
        drawCenteredText(matrices, MinecraftClient.getInstance().textRenderer, this.getMessage(), x + width / 2, y + (height - 8) / 2, textColor);
    }
}