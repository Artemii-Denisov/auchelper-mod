package com.auchelper.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;
import java.util.Random;

public class SafeCommandScreen extends Screen {

    private final String command;
    private int ticksOpen = 0;
    private final int executeTick;
    private final Random random = new Random();

    public SafeCommandScreen(String command) {
        // Передаем пустое название экрана
        super(new LiteralText(""));
        this.command = command;
        // Уменьшенная задержка: 1-3 тика (50-150 мс)
        // Было 3-8, стало намного быстрее, но все еще безопасно (пакет экрана успевает уйти)
        this.executeTick = 1 + random.nextInt(3);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        ticksOpen++;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            client.openScreen(null);
            return;
        }

        // Эмуляция "живого" взгляда (микро-дрожание)
        // Снизили интенсивность в 4 раза (было 0.2f -> стало 0.05f)
        // Это не будет дергать экран, но создаст мат. шум для античита
        if (ticksOpen < executeTick) {
            float pitchNoise = (random.nextFloat() - 0.5f) * 0.05f;
            float yawNoise = (random.nextFloat() - 0.5f) * 0.05f;
            client.player.pitch += pitchNoise;
            client.player.yaw += yawNoise;
        }

        // Момент отправки
        if (ticksOpen == executeTick) {
            client.player.sendChatMessage(command);
        }

        // Закрываемся через 1 тик после отправки
        if (ticksOpen > executeTick) {
            client.openScreen(null);
        }
    }

    @Override
    public void render(MatrixStack matrices, int mouseX, int mouseY, float delta) {
        // Мы НЕ рендерим стандартный фон чата, чтобы не было визуального мусора.
        // Можно отобразить маленький индикатор, что идет отправка.
        if (this.client != null && this.client.textRenderer != null) {
            this.client.textRenderer.drawWithShadow(matrices, new LiteralText("..."), this.width / 2.0f, this.height - 30, 0xAAAAAA);
        }
    }
}
