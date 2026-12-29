package com.auchelper.client;

import com.auchelper.config.CustomBind;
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

        float hudScale = Math.max(0.5f, Math.min(2.0f, state.hudScale));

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

                boolean active = p.matches(held) || p.matchesAuctionLot(held);
                int bg = active ? 0xCC1E3A8A : 0x800F172A;

                matrices.pushMatrix();
                matrices.translate(curX, curY);
                matrices.scale(hudScale, hudScale);

                context.fill(0, 0, listW, 22, bg);
                if (active) renderBorder(context, 0, 0, listW, 22, 0xFFFBBF24);
                else if (state.hudEditing) renderBorder(context, 0, 0, listW, 22, 0x80FBBF24);

                context.drawItem(p.getStack(), 4, 3);

                // Add Sigma if Total Price mode
                if (p.isTotalPrice) {
                    float scale = 0.5f;
                    matrices.pushMatrix();
                    matrices.translate(2, 2);
                    matrices.scale(scale, scale);
                    context.drawText(tr, TextHelper.literal("Σ"), 0, 0, 0xFFFBBF24, false);
                    matrices.popMatrix();
                }

                matrices.pushMatrix();
                matrices.translate(22, 12);
                matrices.scale(priceScale, priceScale);
                context.drawText(tr, TextHelper.literal(price), 0, 0, active ? 0xFFFFFFFF : 0xFFFBBF24, false);
                matrices.popMatrix();

                matrices.popMatrix();
            }
        }

        // Custom Command Bind HUD Widgets
        if (!state.pvpMode && !state.customBinds.isEmpty()) {
            for (CustomBind b : state.customBinds) {
                if (!b.showOnHud) continue;
                int w = getBindWidgetWidth(tr, b);
                int curX = b.x;
                int curY = b.y;

                matrices.pushMatrix();
                matrices.translate(curX, curY);
                matrices.scale(hudScale, hudScale);

                context.fill(0, 0, w, 22, 0x990F172A);
                renderBorder(context, 0, 0, w, 22, state.hudEditing ? 0x80FBBF24 : 0xAA334155);

                context.drawItem(b.getIconStack(), 3, 3);

                String lbl = b.label != null ? b.label : "";
                float lblScale = 0.8f;
                matrices.pushMatrix();
                matrices.translate(21, b.keyCode != -1 ? 4 : 8);
                matrices.scale(lblScale, lblScale);
                context.drawText(tr, TextHelper.literal(lbl), 0, 0, 0xFFE2E8F0, false);
                matrices.popMatrix();

                if (b.keyCode != -1) {
                    String keyTxt = "[" + b.getKeyDisplayName() + "]";
                    matrices.pushMatrix();
                    matrices.translate(21, 13);
                    matrices.scale(0.65f, 0.65f);
                    context.drawText(tr, TextHelper.literal(keyTxt), 0, 0, 0xFFFBBF24, false);
                    matrices.popMatrix();
                }

                matrices.popMatrix();
            }
        }
    }

    public static int getBindWidgetWidth(TextRenderer tr, CustomBind b) {
        String lbl = b.label != null ? b.label : "";
        int lblW = (int) (tr.getWidth(lbl) * 0.8f);
        int keyW = b.keyCode != -1 ? (int) (tr.getWidth("[" + b.getKeyDisplayName() + "]") * 0.65f) : 0;
        return Math.max(46, 22 + Math.max(lblW, keyW) + 6);
    }

    private static void renderBorder(DrawContext context, int x, int y, int w, int h, int color) {
        context.fill(x, y, x + w, y + 1, color);
        context.fill(x, y + h - 1, x + w, y + h, color);
        context.fill(x, y, x + 1, y + h, color);
        context.fill(x + w - 1, y, x + w, y + h, color);
    }
}
