package com.auchelper.client;

import com.auchelper.config.ItemPreset;
import com.auchelper.core.AuctionTracker;
import com.auchelper.util.TextHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import org.joml.Matrix3x2fStack;

public class OverlayRenderer {

    public static void render(DrawContext context, int x, int y, float delta) {
        renderHud(context, delta);
    }

    public static void renderHud(DrawContext context, float delta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ModState state = ModState.getInstance();
        TextRenderer tr = client.textRenderer;
        Matrix3x2fStack matrices = context.getMatrices();

        if (AuctionTracker.getInstance().isScanning()) {
            String status = AuctionTracker.getInstance().getScanStatusText();
            int screenW = client.getWindow().getScaledWidth();
            int w = tr.getWidth(status) + 16;
            int sx = (screenW - w) / 2;
            int sy = 28;
            context.fill(sx, sy, sx + w, sy + 16, 0xDD0F172A);
            renderBorder(context, sx, sy, w, 16, 0xFF38BDF8);
            context.drawText(tr, TextHelper.literal(status), sx + 8, sy + 4, 0xFF38BDF8, false);
        }

        if (state.sniperEnabled && !state.pvpMode) {
            ItemStack held = client.player != null ? client.player.getMainHandStack() : ItemStack.EMPTY;

            for (ItemPreset p : state.itemDatabase) {
                if (!p.isVisible) continue;

                int curX = p.x;
                int curY = p.y;

                String price = TextHelper.formatK(p.pricePerItem);
                float priceScale = 0.7f;
                int priceWidth = (int) (tr.getWidth(price) * priceScale);
                int listW = Math.max(40, 22 + priceWidth + 4);

                boolean active = p.matches(held);
                int bg = active ? 0xCC1E3A8A : 0x800F172A;

                context.fill(curX, curY, curX + listW, curY + 22, bg);
                if (active) renderBorder(context, curX, curY, listW, 22, 0xFFFBBF24);
                else if (state.hudEditing) renderBorder(context, curX, curY, listW, 22, 0x80FBBF24);

                context.drawItem(p.getStack(), curX + 4, curY + 3);

                // Add Sigma if Total Price mode
                if (p.isTotalPrice) {
                    float scale = 0.5f;
                    matrices.pushMatrix();
                    matrices.translate(curX + 2, curY + 2);
                    matrices.scale(scale, scale);
                    context.drawText(tr, TextHelper.literal("Σ"), 0, 0, 0xFFFBBF24, false);
                    matrices.popMatrix();
                }

                matrices.pushMatrix();
                matrices.translate(curX + 22, curY + 12);
                matrices.scale(priceScale, priceScale);
                context.drawText(tr, TextHelper.literal(price), 0, 0, active ? 0xFFFFFFFF : 0xFFFBBF24, false);
                matrices.popMatrix();
            }
        }
    }

    private static void renderBorder(DrawContext context, int x, int y, int w, int h, int color) {
        context.fill(x, y, x + w, y + 1, color);
        context.fill(x, y + h - 1, x + w, y + h, color);
        context.fill(x, y, x + 1, y + h, color);
        context.fill(x + w - 1, y, x + w, y + h, color);
    }
}
