package com.auchelper.client;

import com.auchelper.config.CustomBind;
import com.auchelper.core.AuctionTracker;
import com.auchelper.core.SniperManager;
import com.auchelper.util.TextHelper;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.TextColor;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.net.URI;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public class AucHelperClient implements ClientModInitializer {

    public static final KeyBinding.Category KEY_CATEGORY = KeyBinding.Category.create(Identifier.of("auchelper", "main"));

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

    public static void sendCommand(MinecraftClient client, String command) {
        if (client == null || client.player == null || client.player.networkHandler == null || command == null) return;
        String trimmed = command.trim();
        if (trimmed.isEmpty()) return;
        if (trimmed.startsWith("/")) {
            client.player.networkHandler.sendChatCommand(trimmed.substring(1));
        } else {
            client.player.networkHandler.sendChatMessage(trimmed);
        }
    }

    public static void executeBindCommand(MinecraftClient client, String command) {
        if (client == null || client.player == null || command == null || command.trim().isEmpty()) return;
        String cmd = command.trim();
        if (ModState.getInstance().safeMode) {
            client.setScreen(new SafeCommandScreen(cmd));
        } else {
            if (client.currentScreen != null) client.setScreen(null);
            sendCommand(client, cmd);
        }
    }

    @Override
    public void onInitializeClient() {

        System.out.println("[AucHelper] Starting... Safe Mode: " + (ModState.getInstance().safeMode ? "ENABLED" : "DISABLED"));

        // Reset state on disconnect
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            hasJoinedWorld = false;
            welcomeMessageSent = false;
            AuctionTracker.getInstance().stopScan(false);
        });

        // Auction tooltip comparison with database
        ItemTooltipCallback.EVENT.register((stack, tooltipContext, tooltipType, lines) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            ModState state = ModState.getInstance();
            if (state.pvpMode || !state.auctionHighlightEnabled) return;
            if (!(client.currentScreen instanceof HandledScreen<?> screen) || !AuctionTracker.isAuctionScreen(screen)) return;

            AuctionTracker.LotEvaluation eval = AuctionTracker.evaluateLot(stack);
            if (eval == null) return;

            String baseFormatted = state.formatCurrency(Math.round(eval.preset().pricePerItem));
            String unitSuffix = eval.preset().isTotalPrice ? "¤ (общ)" : "¤/шт";
            long pct = Math.round(eval.diffPercent());
            String statusPart;
            if (eval.isGoodDeal()) {
                statusPart = "§a(Выгодно " + (pct < 0 ? pct + "%" : "<1%") + ")";
            } else if (pct == 0) {
                statusPart = "§7(= базе)";
            } else {
                statusPart = "§c(+" + pct + "%)";
            }

            lines.add(TextHelper.literal("§7[AucHelper] База: §e" + baseFormatted + unitSuffix + " " + statusPart));
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(literal("add")
                .then(argument("price", StringArgumentType.string())
                .then(argument("mode", StringArgumentType.string())
                .executes(context -> {
                    String priceStr = StringArgumentType.getString(context, "price");
                    String modeStr = StringArgumentType.getString(context, "mode");
                    double price = ModState.getInstance().parseNumber(priceStr);
                    boolean isTotal = modeStr.toLowerCase().startsWith("t") || modeStr.toLowerCase().startsWith("v") || modeStr.equals("\u0432\u0441\u0435"); // t, total, vse, etc
                    SniperManager.saveHeldItem(price, isTotal);
                    return 1;
                })))
            );

            dispatcher.register(literal("s")
                .then(argument("query", StringArgumentType.greedyString())
                .executes(context -> {
                    String query = StringArgumentType.getString(context, "query");
                    sendCommand(MinecraftClient.getInstance(), "/ah search " + query);
                    return 1;
                }))
                .executes(context -> {
                    SniperManager.trySellHeldItem();
                    MinecraftClient client = MinecraftClient.getInstance();
                    if (client.player != null) {
                        ItemStack held = client.player.getMainHandStack();
                        if (!held.isEmpty()) sendCommand(client, "/ah search " + held.getName().getString());
                        else sendCommand(client, "/ah search");
                    }
                    return 1;
                })
            );
        });

        // Key Registration
        keyOpenAuction = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.auchelper.open_auction", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, KEY_CATEGORY));
        keyChatSearch = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.auchelper.chat_search", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_PERIOD, KEY_CATEGORY));
        keySmartSearch = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.auchelper.smart_search", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, KEY_CATEGORY));
        keyQuickSell = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.auchelper.quick_sell", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, KEY_CATEGORY));
        keyAutoSell = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.auchelper.auto_sell", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Y, KEY_CATEGORY)); // Default Y
        keyEditHud = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.auchelper.edit_hud", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Z, KEY_CATEGORY));
        keyToggleMenu = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.auchelper.toggle_menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, KEY_CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // Welcome Message Logic
            if (client.player != null) {
                if (!hasJoinedWorld) {
                    hasJoinedWorld = true;
                    joinTime = System.currentTimeMillis();
                } else if (!welcomeMessageSent && System.currentTimeMillis() - joinTime > 4000) {
                    welcomeMessageSent = true;

                    MutableText prefix = TextHelper.literal("[AucHelper] ");
                    prefix.setStyle(Style.EMPTY.withColor(TextColor.fromRgb(0x00AAAA))); // Dark Aqua

                    MutableText main = TextHelper.literal("Обновления, конфиги и связь с автором тут: ");
                    main.setStyle(Style.EMPTY.withColor(TextColor.fromRgb(0xAAAAAA))); // Gray

                    MutableText link = TextHelper.literal("[t.me/made_by_dekander]");
                    link.setStyle(Style.EMPTY
                        .withColor(TextColor.fromRgb(0xFFAA00)) // Gold
                        .withBold(true)
                        .withClickEvent(new ClickEvent.OpenUrl(URI.create("https://t.me/made_by_dekander")))
                        .withHoverEvent(new HoverEvent.ShowText(TextHelper.literal("Нажмите, чтобы открыть канал")))
                    );

                    client.player.sendMessage(prefix.append(main).append(link), false);
                }
            } else {
                hasJoinedWorld = false;
                welcomeMessageSent = false;
            }

            ModState s = ModState.getInstance();
            if (client.player == null) return;

            AuctionTracker.getInstance().onClientTick(client);

            // 1. Open Auction - BLOCKED IN PVP
            while (keyOpenAuction.wasPressed()) {
                if (client.currentScreen == null && !s.pvpMode && System.currentTimeMillis() - lastOpenMenu > 500) {
                    lastOpenMenu = System.currentTimeMillis();
                    if (s.safeMode) client.setScreen(new SafeCommandScreen("/ah"));
                    else sendCommand(client, "/ah");
                }
            }

            // 2. Chat Search - BLOCKED IN PVP
            while (keyChatSearch.wasPressed()) {
                if (client.currentScreen == null && !s.pvpMode) {
                    client.setScreen(new ChatScreen("/ah search ", false));
                }
            }

            // 3. Smart Search - BLOCKED IN PVP
            while (keySmartSearch.wasPressed()) {
                if (client.currentScreen == null && !s.pvpMode && System.currentTimeMillis() - lastSmartSearch > 500) {
                    lastSmartSearch = System.currentTimeMillis();
                    ItemStack held = client.player.getMainHandStack();
                    String cmd = !held.isEmpty() ? "/ah search " + held.getName().getString() : "/ah search";
                    if (s.safeMode) client.setScreen(new SafeCommandScreen(cmd));
                    else sendCommand(client, cmd);
                }
            }

            // 4. Quick Sell - BLOCKED IN PVP
            while (keyQuickSell.wasPressed()) {
                if (client.currentScreen == null && !s.pvpMode && System.currentTimeMillis() - lastQuickSell > 500) {
                    lastQuickSell = System.currentTimeMillis();
                    client.setScreen(new ChatScreen("/ah sell ", false));
                }
            }

            // 5. Auto Sell (DB) - BLOCKED IN PVP
            while (keyAutoSell.wasPressed()) {
                if (client.currentScreen == null && !s.pvpMode && s.sniperEnabled) {
                    SniperManager.trySellHeldItem();
                }
            }

            // 6. Custom Command Binds (Hotkeys) - BLOCKED IN PVP
            if (!s.pvpMode && !s.customBinds.isEmpty()) {
                long now = System.currentTimeMillis();
                long winHandle = client.getWindow().getHandle();
                for (CustomBind bind : s.customBinds) {
                    if (bind.keyCode == -1) continue;
                    boolean down = bind.isMouseKey
                            ? GLFW.glfwGetMouseButton(winHandle, bind.keyCode) == GLFW.GLFW_PRESS
                            : InputUtil.isKeyPressed(client.getWindow(), bind.keyCode);
                    if (down && !bind.wasPressed) {
                        bind.wasPressed = true;
                        if (client.currentScreen == null && now - bind.lastTriggered > 400) {
                            bind.lastTriggered = now;
                            executeBindCommand(client, bind.command);
                        }
                    } else if (!down) {
                        bind.wasPressed = false;
                    }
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
                        if (s.hudEditing) client.setScreen(new MainTradingScreen());
                        else client.setScreen(null);
                    }
                }
            }

            // Menu (Smart Release + No Shift/Ctrl)
            boolean isMenuDown = keyToggleMenu.isPressed();
            if (isMenuDown) {
                if (!wasMenuDown) { validMenuPress = true; wasMenuDown = true; }
                if (client.isShiftPressed() || client.isCtrlPressed()) validMenuPress = false;
            } else {
                if (wasMenuDown) {
                    wasMenuDown = false;
                    if (validMenuPress) {
                        if (s.hudEditing) {
                            s.hudEditing = false; s.save();
                            client.setScreen(new MainTradingScreen());
                        } else {
                            if (client.currentScreen == null) client.setScreen(new MainTradingScreen());
                            else if (client.currentScreen instanceof MainTradingScreen) client.setScreen(null);
                        }
                    }
                }
            }
        });

        HudElementRegistry.addLast(Identifier.of("auchelper", "hud"), (drawContext, tickCounter) -> {
            ModState state = ModState.getInstance();
            MinecraftClient client = MinecraftClient.getInstance();
            // HUD hidden if pvpMode is ON
            if (!client.options.hudHidden && !state.pvpMode) {
                OverlayRenderer.renderHud(drawContext, 1.0f);
                ToastManager.getInstance().render(drawContext);
            }
        });
    }
}
