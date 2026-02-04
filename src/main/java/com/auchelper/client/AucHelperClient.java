package com.auchelper.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding; // Newer yarn mappings
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.LiteralText;
import org.lwjgl.glfw.GLFW;

public class AucHelperClient implements ClientModInitializer {

    public static KeyBinding focusKey;
    public static KeyBinding toggleKey; // Для открытия/закрытия
    public static KeyBinding sellKey;   // Enter (для Alt+Enter)

    @Override
    public void onInitializeClient() {
        // Load State
        ModState.getInstance();
        
        // Register Keybindings
        // Toggle Key (Default: Left Alt) - Show/Hide Overlay
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.auchelper.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_LEFT_ALT,
                "category.auchelper"
        ));

        // Focus Key (Default: Right Alt) - Enable Cursor
        focusKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.auchelper.focus",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_ALT,
                "category.auchelper"
        ));

        // Sell Key (Default: Enter) - Used with Alt
        sellKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.auchelper.sell",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_ENTER, 
                "category.auchelper"
        ));

        // Register Tick Event
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ModState state = ModState.getInstance();
            
            // Toggle Logic
            if (toggleKey.wasPressed()) {
                state.isWindowVisible = !state.isWindowVisible;
                state.save();
            }
            
            if (!state.isWindowVisible) return;

            // Focus Logic
            if (focusKey.wasPressed()) {
                if (client.currentScreen == null) {
                    client.openScreen(new OverlayScreen());
                } else if (client.currentScreen instanceof OverlayScreen) {
                    client.openScreen(null);
                }
            }
            
            // Sell Logic (Alt + Key)
            if (sellKey.wasPressed()) {
                long window = MinecraftClient.getInstance().getWindow().getHandle();
                boolean isAltDown = InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_LEFT_ALT) || InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_RIGHT_ALT);
                
                if (isAltDown) {
                    long price = state.getSellPrice();
                    if (client.player != null && price > 0) {
                        client.player.sendChatMessage("/ah sell " + price);
                        client.inGameHud.getChatHud().addMessage(new LiteralText("§a[AucHelper] §fЛот выставлен за: §e" + price));
                    }
                }
            }
        });

        // Register HUD Renderer
        HudRenderCallback.EVENT.register((matrices, tickDelta) -> {
            ModState state = ModState.getInstance();
            MinecraftClient client = MinecraftClient.getInstance();
            if (state.isWindowVisible && state.isPinned && !client.options.hudHidden && !(client.currentScreen instanceof OverlayScreen)) {
                OverlayRenderer.render(matrices, state.x, state.y, 1.0f);
            }
        });
    }
}