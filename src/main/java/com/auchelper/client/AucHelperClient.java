package com.auchelper.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;

public class AucHelperClient implements ClientModInitializer {

    private long lastSell = 0;
    private long lastToggle = 0;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ModState s = ModState.getInstance();
            if (client.player == null) return;
            
            long window = client.getWindow().getHandle();
            
            // Dynamic Sell Key
            if (InputUtil.isKeyPressed(window, s.sellKeyCode)) {
                if (client.currentScreen == null && !s.pvpMode && s.sniperEnabled) {
                    if (System.currentTimeMillis() - lastSell > 500) {
                        com.auchelper.core.SniperManager.trySellHeldItem();
                        lastSell = System.currentTimeMillis();
                    }
                }
            }
            
            // Dynamic Toggle Key
            if (InputUtil.isKeyPressed(window, s.toggleKeyCode)) {
                if (System.currentTimeMillis() - lastToggle > 300) {
                    lastToggle = System.currentTimeMillis();
                    
                    if (s.hudEditing) {
                        // If HUD editing is ON, pressing menu key turns it OFF (and opens menu potentially, but TZ says "Toggles off")
                        // TZ: "Для выхода из режима игрок снова нажимает Alt (открывает меню) -> Тумблер автоматически сбрасывается в ВЫКЛ."
                        s.hudEditing = false;
                        s.save();
                        client.openScreen(new MainTradingScreen());
                    } else {
                        // Normal toggle behavior
                        if (client.currentScreen == null) client.openScreen(new MainTradingScreen());
                        else if (client.currentScreen instanceof MainTradingScreen) client.openScreen(null);
                    }
                }
            }
        });

        HudRenderCallback.EVENT.register((matrices, tickDelta) -> {
            ModState state = ModState.getInstance();
            MinecraftClient client = MinecraftClient.getInstance();
            // Render HUD if allowed.
            // Main window is handled by MainTradingScreen, so we only care about HUD here.
            // HUD is visible if:
            // 1. Not in PvP mode
            // 2. HUD editing is ON OR Sniper is enabled
            if (!client.options.hudHidden) {
                // If main screen is open, we usually still render HUD behind it?
                // TZ doesn't specify strictly, but standard behavior is yes.
                // However, OverlayRenderer handles logic for "visible only if enabled".
                OverlayRenderer.renderHud(matrices, 1.0f);
            }
            // No toasts anymore.
        });
    }
}