package com.auchelper.mixin;

import com.auchelper.client.AucHelperClient;
import com.auchelper.client.CustomButton;
import com.auchelper.client.MainTradingScreen;
import com.auchelper.client.ModState;
import com.auchelper.client.SafeCommandScreen;
import com.auchelper.config.CustomBind;
import com.auchelper.core.AuctionTracker;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin extends Screen {

    @Shadow
    protected Slot focusedSlot;

    @Shadow
    protected int x;

    @Shadow
    protected int y;

    @Shadow
    protected int backgroundWidth;

    @Unique
    private final List<CustomButton> auchelper$invButtons = new ArrayList<>();

    @Unique
    private final List<CustomBind> auchelper$invButtonBinds = new ArrayList<>(); // null entry = main AucHelper button

    @Unique
    private CustomButton auchelper$draggingBtn = null;

    @Unique
    private CustomBind auchelper$draggingBind = null;

    @Unique
    private boolean auchelper$draggingMenuBtn = false;

    @Unique
    private double auchelper$dragOffsetX = 0;

    @Unique
    private double auchelper$dragOffsetY = 0;

    protected HandledScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void auchelper$addInventoryMiniMenu(CallbackInfo ci) {
        auchelper$invButtons.clear();
        auchelper$invButtonBinds.clear();
        auchelper$draggingBtn = null;
        auchelper$draggingBind = null;
        auchelper$draggingMenuBtn = false;

        ModState state = ModState.getInstance();
        if (!state.inventoryButtonsEnabled || state.pvpMode) return;

        HandledScreen<?> self = (HandledScreen<?>) (Object) this;
        if (!(self instanceof InventoryScreen)) return;

        float scale = Math.max(0.6f, Math.min(1.6f, state.invButtonScale));
        int btnH = Math.max(12, Math.round(18 * scale));
        int rowStep = btnH + 3;

        int startX = this.x;
        int curX = startX;
        int btnY = Math.max(4, this.y - btnH - 4);
        int maxRight = this.x + this.backgroundWidth;

        // Main AucHelper button
        int menuW = Math.round(58 * scale);
        int menuBx = state.hasCustomInvMenuPos ? (this.x + state.invMenuOffsetX) : curX;
        int menuBy = state.hasCustomInvMenuPos ? (this.y + state.invMenuOffsetY) : btnY;
        CustomButton menuBtn = new CustomButton(menuBx, menuBy, menuW, btnH, "AucHelper", b -> {
            MinecraftClient client = MinecraftClient.getInstance();
            client.setScreen(new MainTradingScreen());
        }, CustomButton.Type.SECONDARY);
        menuBtn.setContentScale(scale);
        this.addDrawableChild(menuBtn);
        auchelper$invButtons.add(menuBtn);
        auchelper$invButtonBinds.add(null);
        if (!state.hasCustomInvMenuPos) {
            curX += menuW + 4;
        }

        // Render all CustomBinds enabled for inventory (with item icons!)
        MinecraftClient client = MinecraftClient.getInstance();
        for (CustomBind bind : state.customBinds) {
            if (!bind.showInInventory) continue;
            String lbl = bind.label != null ? bind.label : "";
            int textW = client.textRenderer.getWidth(lbl);
            int baseW = Math.max(22, 20 + (lbl.isEmpty() ? 0 : textW + 5));
            int btnW = Math.round(baseW * scale);

            int bx;
            int by;
            if (bind.hasCustomInvPos) {
                bx = this.x + bind.invOffsetX;
                by = this.y + bind.invOffsetY;
            } else {
                if (curX + btnW > maxRight && curX > startX) {
                    curX = startX;
                    btnY = Math.max(4, btnY - rowStep);
                }
                bx = curX;
                by = btnY;
                curX += btnW + 4;
            }

            CustomButton cb = new CustomButton(bx, by, btnW, btnH, lbl, b -> {
                AucHelperClient.executeBindCommand(MinecraftClient.getInstance(), bind.command);
            }, CustomButton.Type.SECONDARY);
            cb.setIconStack(bind.getIconStack());
            cb.setContentScale(scale);
            this.addDrawableChild(cb);
            auchelper$invButtons.add(cb);
            auchelper$invButtonBinds.add(bind);
        }
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void auchelper$syncInventoryButtons(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (auchelper$invButtons.isEmpty()) return;

        // Fail-safe: if RMB was released while InventoryScreen swallowed mouseReleased, finish drag & save immediately
        if (auchelper$draggingBtn != null) {
            long handle = MinecraftClient.getInstance().getWindow().getHandle();
            if (GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_RIGHT) != GLFW.GLFW_PRESS) {
                auchelper$draggingBtn = null;
                auchelper$draggingBind = null;
                auchelper$draggingMenuBtn = false;
                ModState.getInstance().save();
            }
        }

        // Keep custom-positioned buttons synced to actual (this.x, this.y) even when Recipe Book shifts the inventory
        ModState state = ModState.getInstance();
        for (int i = 0; i < auchelper$invButtons.size(); i++) {
            CustomButton btn = auchelper$invButtons.get(i);
            if (btn == auchelper$draggingBtn) continue;
            CustomBind bind = auchelper$invButtonBinds.get(i);
            if (bind == null) {
                if (state.hasCustomInvMenuPos) {
                    btn.setX(this.x + state.invMenuOffsetX);
                    btn.setY(this.y + state.invMenuOffsetY);
                }
            } else if (bind.hasCustomInvPos) {
                btn.setX(this.x + bind.invOffsetX);
                btn.setY(this.y + bind.invOffsetY);
            }
        }
    }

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
            int sx = slot.x;
            int sy = slot.y;
            // Semi-transparent green fill + crisp 1px green border
            context.fill(sx, sy, sx + 16, sy + 16, 0x5522C55E);
            context.fill(sx, sy, sx + 16, sy + 1, 0xFF22C55E);
            context.fill(sx, sy + 15, sx + 16, sy + 16, 0xFF22C55E);
            context.fill(sx, sy, sx + 1, sy + 16, 0xFF22C55E);
            context.fill(sx + 15, sy, sx + 16, sy + 16, 0xFF22C55E);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void auchelper$handleMouseClicked(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        ModState state = ModState.getInstance();
        if (state.pvpMode) return;

        // Right-click on any inventory mini-menu button -> start dragging it freely!
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT && !auchelper$invButtons.isEmpty()) {
            double mx = click.x();
            double my = click.y();
            for (int i = 0; i < auchelper$invButtons.size(); i++) {
                CustomButton btn = auchelper$invButtons.get(i);
                if (mx >= btn.getX() && mx <= btn.getX() + btn.getWidth()
                        && my >= btn.getY() && my <= btn.getY() + btn.getHeight()) {
                    auchelper$draggingBtn = btn;
                    auchelper$draggingBind = auchelper$invButtonBinds.get(i);
                    auchelper$draggingMenuBtn = (auchelper$draggingBind == null);
                    auchelper$dragOffsetX = mx - btn.getX();
                    auchelper$dragOffsetY = my - btn.getY();
                    cir.setReturnValue(true);
                    return;
                }
            }
        }

        // Middle-click on any slot -> quick add to database
        if (click.button() != GLFW.GLFW_MOUSE_BUTTON_MIDDLE) return;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && client.player.isCreative()) return;

        if (this.focusedSlot == null || !this.focusedSlot.hasStack()) return;

        HandledScreen<?> self = (HandledScreen<?>) (Object) this;
        AuctionTracker.getInstance().addFromMiddleClick(self, this.focusedSlot);
        cir.setReturnValue(true);
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void auchelper$handleMouseDragged(Click click, double offsetX, double offsetY, CallbackInfoReturnable<Boolean> cir) {
        if (auchelper$draggingBtn != null && click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            int newX = (int) Math.round(click.x() - auchelper$dragOffsetX);
            int newY = (int) Math.round(click.y() - auchelper$dragOffsetY);
            newX = Math.max(2, Math.min(this.width - auchelper$draggingBtn.getWidth() - 2, newX));
            newY = Math.max(2, Math.min(this.height - auchelper$draggingBtn.getHeight() - 2, newY));

            auchelper$draggingBtn.setX(newX);
            auchelper$draggingBtn.setY(newY);

            if (auchelper$draggingMenuBtn) {
                ModState state = ModState.getInstance();
                state.hasCustomInvMenuPos = true;
                state.invMenuOffsetX = newX - this.x;
                state.invMenuOffsetY = newY - this.y;
                state.save();
            } else if (auchelper$draggingBind != null) {
                auchelper$draggingBind.hasCustomInvPos = true;
                auchelper$draggingBind.invOffsetX = newX - this.x;
                auchelper$draggingBind.invOffsetY = newY - this.y;
                ModState.getInstance().save();
            }
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void auchelper$handleMouseReleased(Click click, CallbackInfoReturnable<Boolean> cir) {
        if (auchelper$draggingBtn != null && click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            auchelper$draggingBtn = null;
            auchelper$draggingBind = null;
            auchelper$draggingMenuBtn = false;
            ModState.getInstance().save();
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void auchelper$hoverSmartSearch(KeyInput input, CallbackInfoReturnable<Boolean> cir) {
        ModState state = ModState.getInstance();
        if (state.pvpMode) return;
        if (AucHelperClient.keySmartSearch == null || !AucHelperClient.keySmartSearch.matchesKey(input)) return;
        if (this.focusedSlot == null || !this.focusedSlot.hasStack()) return;

        String name = this.focusedSlot.getStack().getName().getString().replaceAll("§.", "").trim();
        if (name.isEmpty()) return;

        MinecraftClient client = MinecraftClient.getInstance();
        String cmd = "/ah search " + name;
        if (state.safeMode) {
            client.setScreen(new SafeCommandScreen(cmd));
        } else {
            client.setScreen(null);
            AucHelperClient.sendCommand(client, cmd);
        }
        cir.setReturnValue(true);
    }
}
