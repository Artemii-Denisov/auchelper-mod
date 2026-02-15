package com.auchelper.client;

import com.auchelper.util.TextHelper;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.text.LiteralText;
import net.minecraft.text.MutableText;
import net.minecraft.client.option.KeyBinding;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.command.v1.ClientCommandManager;
import static net.fabricmc.fabric.api.client.command.v1.ClientCommandManager.literal;
import static net.fabricmc.fabric.api.client.command.v1.ClientCommandManager.argument;
import com.mojang.brigadier.arguments.StringArgumentType;
import org.lwjgl.glfw.GLFW;

public class AucHelperClient implements ClientModInitializer {

    public static KeyBinding keyOpenAuction;
    public static KeyBinding keyChatSearch;
    public static KeyBinding keySmartSearch;
    public static KeyBinding keyQuickSell;
    public static KeyBinding keyAutoSell; // Restored Instant Sell
    public static KeyBinding keyEditHud;
    public static KeyBinding keyToggleMenu;

    private boolean wasMenuDown = false;
    private boolean validMenuPress = false;
    
    private boolean wasEditDown = false;
    private boolean validEditPress = false;

    private long lastOpenMenu = 0;
    private long lastQuickSell = 0;
    private long lastSmartSearch = 0;
    
    // Welcome Message State
    private boolean hasJoinedWorld = false;
    private long joinTime = 0;
    private boolean welcomeMessageSent = false;

    @Override
    public void onInitializeClient() {
        
        System.out.println("[AucHelper] Starting... Safe Mode: " + (ModState.getInstance().safeMode ? "ENABLED" : "DISABLED"));
        
        // Reset state on disconnect
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            hasJoinedWorld = false;
            welcomeMessageSent = false;
        });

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
                com.auchelper.core.SniperManager.trySellHeldItem();
                MinecraftClient client = MinecraftClient.getInstance();
                if (client.player != null) {
                    ItemStack held = client.player.getMainHandStack();
                    if (!held.isEmpty()) client.player.sendChatMessage("/ah search " + held.getName().getString());
                    else client.player.sendChatMessage("/ah search");
                }
                return 1;
            })
        );
        
        // Key Registration
        keyOpenAuction = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.auchelper.open_auction", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, "category.auchelper"));
        keyChatSearch = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.auchelper.chat_search", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_PERIOD, "category.auchelper"));
        keySmartSearch = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.auchelper.smart_search", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, "category.auchelper"));
        keyQuickSell = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.auchelper.quick_sell", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, "category.auchelper"));
        keyAutoSell = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.auchelper.auto_sell", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Y, "category.auchelper")); // Default Y
        keyEditHud = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.auchelper.edit_hud", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Z, "category.auchelper"));
        keyToggleMenu = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.auchelper.toggle_menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "category.auchelper"));
        
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // Welcome Message Logic
            if (client.player != null) {
                if (!hasJoinedWorld) {
                    hasJoinedWorld = true;
                    joinTime = System.currentTimeMillis();
                } else if (!welcomeMessageSent && System.currentTimeMillis() - joinTime > 4000) {
                    welcomeMessageSent = true;
                    // Using TextHelper logic where possible, but for complex styling keeping it clean
                    // Since TextHelper returns Text (which is parent of MutableText), we cast for styling chains if needed
                    // or just use TextHelper for simple parts.
                    
                    MutableText prefix = (MutableText) TextHelper.literal("[AucHelper] ");
                    prefix.setStyle(net.minecraft.text.Style.EMPTY.withColor(net.minecraft.text.TextColor.fromRgb(0x00AAAA))); // Dark Aqua
                    
                    MutableText main = (MutableText) TextHelper.literal("Обновления, конфиги и связь с автором тут: ");
                    main.setStyle(net.minecraft.text.Style.EMPTY.withColor(net.minecraft.text.TextColor.fromRgb(0xAAAAAA))); // Gray
                    
                    MutableText link = (MutableText) TextHelper.literal("[t.me/made_by_dekander]");
                    link.setStyle(net.minecraft.text.Style.EMPTY
                        .withColor(net.minecraft.text.TextColor.fromRgb(0xFFAA00)) // Gold
                        .withBold(true)
                        .withClickEvent(new net.minecraft.text.ClickEvent(net.minecraft.text.ClickEvent.Action.OPEN_URL, "https://t.me/made_by_dekander"))
                        .withHoverEvent(new net.minecraft.text.HoverEvent(net.minecraft.text.HoverEvent.Action.SHOW_TEXT, TextHelper.literal("Нажмите, чтобы открыть канал")))
                    );
                    
                    client.player.sendMessage(prefix.append(main).append(link), false);
                }
            } else {
                hasJoinedWorld = false;
                welcomeMessageSent = false;
            }

            ModState s = ModState.getInstance();
            if (client.player == null) return;
            
            // 1. Open Auction - BLOCKED IN PVP (per last request)
                    while (keyOpenAuction.wasPressed()) {
                        if (client.currentScreen == null && !s.pvpMode && System.currentTimeMillis() - lastOpenMenu > 500) {
                            lastOpenMenu = System.currentTimeMillis();
                            if (s.safeMode) client.openScreen(new SafeCommandScreen("/ah"));
                            else client.player.sendChatMessage("/ah");
                        }
                    }
                    
                    // 2. Chat Search - BLOCKED IN PVP
                    while (keyChatSearch.wasPressed()) {
                        if (client.currentScreen == null && !s.pvpMode) {
                            client.openScreen(new net.minecraft.client.gui.screen.ChatScreen("/ah search "));
                        }
                    }
                    
                    // 3. Smart Search - BLOCKED IN PVP
                    while (keySmartSearch.wasPressed()) {
                        if (client.currentScreen == null && !s.pvpMode && System.currentTimeMillis() - lastSmartSearch > 500) {
                            lastSmartSearch = System.currentTimeMillis();
                            ItemStack held = client.player.getMainHandStack();
                            String cmd = !held.isEmpty() ? "/ah search " + held.getName().getString() : "/ah search";
                            if (s.safeMode) client.openScreen(new SafeCommandScreen(cmd));
                            else client.player.sendChatMessage(cmd);
                        }
                    }
                    
                    // 4. Quick Sell - BLOCKED IN PVP
                    while (keyQuickSell.wasPressed()) {
                        if (client.currentScreen == null && !s.pvpMode && System.currentTimeMillis() - lastQuickSell > 500) {
                            lastQuickSell = System.currentTimeMillis();
                            client.openScreen(new net.minecraft.client.gui.screen.ChatScreen("/ah sell "));
                        }
                    }
                    
                    // 5. Auto Sell (DB) - BLOCKED IN PVP
                    while (keyAutoSell.wasPressed()) {
                        if (client.currentScreen == null && !s.pvpMode && s.sniperEnabled) {
                            com.auchelper.core.SniperManager.trySellHeldItem();
                        }
                    }
                    
                    // Edit HUD (Smart Release)
            boolean isEditDown = keyEditHud.isPressed();
            if (isEditDown) {
                if (!wasEditDown) { validEditPress = true; wasEditDown = true; }
            } else {
                if (wasEditDown) {
                    wasEditDown = false;
                    // Blocked in PvP mode
                    if (validEditPress && !s.pvpMode && (client.currentScreen == null || client.currentScreen instanceof MainTradingScreen)) {
                        s.hudEditing = !s.hudEditing;
                        s.save();
                        if (s.hudEditing) client.openScreen(new MainTradingScreen());
                        else client.openScreen(null);
                    }
                }
            }
            
            // Menu (Smart Release + No Shift/Ctrl)
            boolean isMenuDown = keyToggleMenu.isPressed();
            if (isMenuDown) {
                if (!wasMenuDown) { validMenuPress = true; wasMenuDown = true; }
                if (net.minecraft.client.gui.screen.Screen.hasShiftDown() || net.minecraft.client.gui.screen.Screen.hasControlDown()) validMenuPress = false;
            } else {
                if (wasMenuDown) {
                    wasMenuDown = false;
                    if (validMenuPress) {
                        if (s.hudEditing) {
                            s.hudEditing = false; s.save();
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
            // HUD hidden if pvpMode is ON
            if (!client.options.hudHidden && !state.pvpMode) {
                OverlayRenderer.renderHud(matrices, 1.0f);
            }
        });

    }

}