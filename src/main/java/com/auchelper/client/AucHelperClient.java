package com.auchelper.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.fabricmc.fabric.api.client.command.v1.ClientCommandManager;
import static net.fabricmc.fabric.api.client.command.v1.ClientCommandManager.literal;
import static net.fabricmc.fabric.api.client.command.v1.ClientCommandManager.argument;
import com.mojang.brigadier.arguments.StringArgumentType;
import org.lwjgl.glfw.GLFW;

public class AucHelperClient implements ClientModInitializer {

    private long lastSell = 0;
    private long lastSearch = 0;
    
    // Toggle Key State
    private boolean wasToggleDown = false;
    private boolean validTogglePress = false;
    
    // Edit HUD Key State
    private boolean wasEditHudDown = false;
    private boolean validEditHudPress = false;
    
    // Dot Key State
    private boolean wasDotDown = false;

    @Override
    public void onInitializeClient() {
        ClientCommandManager.DISPATCHER.register(literal("add")
            .then(argument("price", StringArgumentType.string())
            .then(argument("mode", StringArgumentType.string())
            .executes(context -> {
                String priceStr = StringArgumentType.getString(context, "price");
                String modeStr = StringArgumentType.getString(context, "mode");
                double price = ModState.getInstance().parseNumber(priceStr);
                boolean isTotal = modeStr.toLowerCase().startsWith("t") || modeStr.toLowerCase().startsWith("v") || modeStr.equals("\u0432\u0441\u0435"); // t, total, vse, etc
                com.auchelper.core.SniperManager.saveHeldItem(price, isTotal);
                return 1;
            })))
        );
        
        ClientCommandManager.DISPATCHER.register(literal("s")
            .then(argument("query", StringArgumentType.greedyString())
            .executes(context -> {
                String query = StringArgumentType.getString(context, "query");
                MinecraftClient.getInstance().player.sendChatMessage("/ah search " + query);
                return 1;
            }))
            .executes(context -> {
                com.auchelper.core.SniperManager.trySellHeldItem(); // No, search!
                // Search logic duplicate?
                MinecraftClient client = MinecraftClient.getInstance();
                if (client.player != null) {
                    ItemStack held = client.player.getMainHandStack();
                    if (!held.isEmpty()) client.player.sendChatMessage("/ah search " + held.getName().getString());
                    else client.player.sendChatMessage("/ah search");
                }
                return 1;
            })
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ModState s = ModState.getInstance();
            if (client.player == null) return;
            
            long window = client.getWindow().getHandle();
            
            // Chat Search Shortcut
            boolean isChatSearchDown = InputUtil.isKeyPressed(window, s.chatSearchKeyCode);
            if (isChatSearchDown && !wasDotDown) {
                if (client.currentScreen == null && !s.pvpMode) {
                    client.openScreen(new net.minecraft.client.gui.screen.ChatScreen("/ah search "));
                }
            }
            wasDotDown = isChatSearchDown;
            
            // Dynamic Sell Key
            if (InputUtil.isKeyPressed(window, s.sellKeyCode)) {
                if (client.currentScreen == null && !s.pvpMode && s.sniperEnabled) {
                    if (System.currentTimeMillis() - lastSell > 500) {
                        com.auchelper.core.SniperManager.trySellHeldItem();
                        lastSell = System.currentTimeMillis();
                    }
                }
            }
            
            // Dynamic Search Key
            if (InputUtil.isKeyPressed(window, s.searchKeyCode)) {
                if (client.currentScreen == null && System.currentTimeMillis() - lastSearch > 500) {
                    lastSearch = System.currentTimeMillis();
                    if (client.player != null) {
                        ItemStack held = client.player.getMainHandStack();
                        if (!held.isEmpty()) {
                            client.player.sendChatMessage("/ah search " + held.getName().getString());
                        } else {
                            client.player.sendChatMessage("/ah search");
                        }
                    }
                }
            }
            
            // Dynamic Edit HUD Key
            boolean isEditHudDown = InputUtil.isKeyPressed(window, s.editHudKeyCode);
            if (isEditHudDown) {
                if (!wasEditHudDown) { validEditHudPress = true; wasEditHudDown = true; }
            } else {
                if (wasEditHudDown) {
                    wasEditHudDown = false;
                    if (validEditHudPress && (client.currentScreen == null || client.currentScreen instanceof MainTradingScreen)) {
                        s.hudEditing = !s.hudEditing;
                        s.save();
                        if (s.hudEditing) client.openScreen(new MainTradingScreen());
                        else client.openScreen(null);
                    }
                }
            }
            
            // Dynamic Toggle Key (Smart Release Logic)
            boolean isToggleDown = InputUtil.isKeyPressed(window, s.toggleKeyCode);
            
            if (isToggleDown) {
                if (!wasToggleDown) {
                    // Just pressed
                    validTogglePress = true;
                    wasToggleDown = true;
                }
                
                // If Shift or Ctrl is pressed while Alt is held -> Invalidate
                if (net.minecraft.client.gui.screen.Screen.hasShiftDown() || net.minecraft.client.gui.screen.Screen.hasControlDown()) {
                    validTogglePress = false;
                }
            } else {
                if (wasToggleDown) {
                    // Just released
                    wasToggleDown = false;
                    
                    if (validTogglePress) {
                        // Action!
                        if (s.hudEditing) {
                            s.hudEditing = false;
                            s.save();
                            client.openScreen(new MainTradingScreen());
                        } else {
                            if (client.currentScreen == null) client.openScreen(new MainTradingScreen());
                            else if (client.currentScreen instanceof MainTradingScreen) client.openScreen(null);
                        }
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