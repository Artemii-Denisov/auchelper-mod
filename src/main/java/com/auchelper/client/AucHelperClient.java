package com.auchelper.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding; // Correct package for newer Yarn mappings
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.LiteralText;
import org.lwjgl.glfw.GLFW;

public class AucHelperClient implements ClientModInitializer {

    public static KeyBinding focusKey;
    public static KeyBinding globalSellKey;

    @Override
    public void onInitializeClient() {
        System.out.println("AucHelper Pro: Initialization started...");
        
        // Register Keybindings
        focusKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.auchelper.focus",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_ALT,
                "category.auchelper"
        ));

        globalSellKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.auchelper.sell",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_ENTER, 
                "category.auchelper"
        ));

        // Register Tick Event for Input Handling
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (focusKey.wasPressed()) {
                if (client.currentScreen == null) {
                    client.openScreen(new OverlayScreen());
                } else if (client.currentScreen instanceof OverlayScreen) {
                    client.openScreen(null);
                }
            }
            
            if (globalSellKey.wasPressed()) {
                long window = MinecraftClient.getInstance().getWindow().getHandle();
                boolean isAltDown = InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_LEFT_ALT) || InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_RIGHT_ALT);
                
                if (isAltDown) {
                    ModState state = ModState.getInstance();
                    long price = state.getResultPrice();
                    if (client.player != null) {
                        if (price > 0) {
                            client.player.sendChatMessage("/ah sell " + price);
                            client.inGameHud.getChatHud().addMessage(new LiteralText("§a[AucHelper] §fSelling for: §e" + price));
                        } else {
                            client.inGameHud.getChatHud().addMessage(new LiteralText("§c[AucHelper] §fInvalid price (0). Check input."));
                        }
                    }
                }
            }
        });

        // Register HUD Renderer
        HudRenderCallback.EVENT.register((matrices, tickDelta) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            // Show pinned HUD only if not in overlay screen and HUD is not hidden (F1)
            if (!(client.currentScreen instanceof OverlayScreen) && ModState.getInstance().isPinned && !client.options.hudHidden) {
                OverlayRenderer.render(matrices, ModState.getInstance().x, ModState.getInstance().y, 1.0f);
            }
        });
    }
}
