package com.auchelper.mixin;

import com.auchelper.client.ModState;
import com.auchelper.core.AuctionTracker;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin {

    @Inject(method = "drawSlot", at = @At("HEAD"))
    private void auchelper$highlightProfitableSlot(DrawContext context, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        ModState state = ModState.getInstance();
        if (!state.auctionHighlightEnabled || state.pvpMode) return;

        HandledScreen<?> self = (HandledScreen<?>) (Object) this;
        if (!AuctionTracker.isAuctionScreen(self)) return;

        int limit = AuctionTracker.getAuctionSlotLimit(self.getScreenHandler());
        if (slot.id < 0 || slot.id >= limit) return;
        if (!slot.hasStack()) return;

        AuctionTracker.LotEvaluation eval = AuctionTracker.evaluateLot(slot.getStack());
        if (eval != null && eval.isGoodDeal()) {
            int x = slot.x;
            int y = slot.y;
            // Semi-transparent green fill + crisp 1px green border
            context.fill(x, y, x + 16, y + 16, 0x5522C55E);
            context.fill(x, y, x + 16, y + 1, 0xFF22C55E);
            context.fill(x, y + 15, x + 16, y + 16, 0xFF22C55E);
            context.fill(x, y, x + 1, y + 16, 0xFF22C55E);
            context.fill(x + 15, y, x + 16, y + 16, 0xFF22C55E);
        }
    }
}
