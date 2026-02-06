package com.auchelper.client;

import com.auchelper.config.ItemPreset;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.text.LiteralText;
import net.minecraft.util.Identifier;
import net.minecraft.util.registry.Registry;

public class OverlayRenderer extends DrawableHelper {

    public static void render(MatrixStack matrices, int x, int y, float delta) {
        renderHud(matrices, delta);
    }

    public static void renderHud(MatrixStack matrices, float delta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ModState state = ModState.getInstance();
        TextRenderer tr = client.textRenderer;

        if (state.sniperEnabled && !state.pvpMode) {
            ItemStack held = client.player != null ? client.player.getMainHandStack() : ItemStack.EMPTY;
            
            for (ItemPreset p : state.itemDatabase) {
                if (!p.isVisible && !state.hudEditing) continue;
                
                int curX = p.x;
                int curY = p.y;
                int listW = 40;
                
                boolean active = p.matches(held);
                int bg = active ? 0xCC1E3A8A : 0x800F172A;
                
                fill(matrices, curX, curY, curX + listW, curY + 22, bg);
                if (active) renderBorder(matrices, curX, curY, listW, 22, 0xFFFBBF24);
                else if (state.hudEditing) renderBorder(matrices, curX, curY, listW, 22, 0x80FBBF24);
                
                ItemStack stack = new ItemStack(Registry.ITEM.get(new Identifier(p.itemId)));
                client.getItemRenderer().renderInGuiWithOverrides(stack, curX + 4, curY + 3);
                
                String price = formatK(p.pricePerItem);
                
                // Add Sigma if Total Price mode
                if (p.isTotalPrice) {
                    float scale = 0.5f;
                    matrices.push();
                    matrices.translate(curX + 2, curY + 2, 0);
                    matrices.scale(scale, scale, 1.0f);
                    tr.draw(matrices, new LiteralText("Σ"), 0, 0, 0xFFFBBF24);
                    matrices.pop();
                }
                
                float scale = 0.7f;
                matrices.push();
                matrices.translate(curX + 22, curY + 12, 0);
                matrices.scale(scale, scale, 1.0f);
                tr.draw(matrices, new LiteralText(price), 0, 0, active ? 0xFFFFFFFF : 0xFFFBBF24);
                matrices.pop();
            }
        }
    }

    private static void renderBorder(MatrixStack m, int x, int y, int w, int h, int color) {
        fill(m, x, y, x + w, y + 1, color);
        fill(m, x, y + h - 1, x + w, y + h, color);
        fill(m, x, y, x + 1, y + h, color);
        fill(m, x + w - 1, y, x + w, y + h, color);
    }

    private static String formatK(double n) {
        if (n >= 1000000) return String.format("%.1fm", n/1000000.0).replace(",", ".");
        if (n >= 1000) return String.format("%.1fk", n/1000.0).replace(",", ".");
        return String.valueOf((int)n);
    }
}