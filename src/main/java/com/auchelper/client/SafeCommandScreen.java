package com.auchelper.client;

import com.auchelper.util.TextHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

import java.util.Random;

public class SafeCommandScreen extends Screen {

    private final String command;
    private int ticksOpen = 0;
    private final int executeTick;
    private final Random random = new Random();

    public SafeCommandScreen(String command) {
        super(TextHelper.literal(""));
        this.command = command;
        // Уменьшенная задержка: 1-3 тика (50-150 мс)
        this.executeTick = 1 + random.nextInt(3);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        ticksOpen++;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            client.setScreen(null);
            return;
        }

        // Эмуляция "живого" взгляда (микро-дрожание)
        if (ticksOpen < executeTick) {
            float pitchNoise = (random.nextFloat() - 0.5f) * 0.05f;
            float yawNoise = (random.nextFloat() - 0.5f) * 0.05f;
            client.player.setPitch(client.player.getPitch() + pitchNoise);
            client.player.setYaw(client.player.getYaw() + yawNoise);
        }

        // Момент отправки
        if (ticksOpen == executeTick) {
            AucHelperClient.sendCommand(client, command);
        }

        // Закрываемся через 1 тик после отправки
        if (ticksOpen > executeTick) {
            client.setScreen(null);
        }
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Не рендерим стандартный размытый фон чата
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (this.client != null && this.client.textRenderer != null) {
            context.drawTextWithShadow(this.client.textRenderer, TextHelper.literal("..."), this.width / 2, this.height - 30, 0xFFAAAAAA);
        }
    }
}
