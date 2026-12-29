package com.auchelper.core;

import com.auchelper.client.AucHelperClient;
import com.auchelper.client.ModState;
import com.auchelper.client.SafeCommandScreen;
import com.auchelper.config.ItemPreset;
import com.auchelper.util.TextHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

import java.util.Optional;

public class SniperManager {

    public static void trySellHeldItem() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        ItemStack held = client.player.getMainHandStack();
        if (held.isEmpty()) return;

        ItemPreset matched = ModState.getInstance().getMatchingPreset(held);
        Optional<ItemPreset> preset = Optional.ofNullable(matched);

        if (preset.isPresent()) {
            ItemPreset p = preset.get();
            long total;

            if (p.isTotalPrice) {
                // Total price mode: use stored price directly
                total = Math.round(p.pricePerItem);
            } else {
                // Per item mode: calc based on stack
                total = Math.round(p.pricePerItem * held.getCount());
            }

            ModState s = ModState.getInstance();
            String command = s.formatSellCommand(total);

            if (s.safeMode) {
                // Safe Mode: Delay + Emulation
                client.setScreen(new SafeCommandScreen(command));
            } else {
                // Fast Mode: Instant
                AucHelperClient.sendCommand(client, command);
            }

            String fullTag = s.sellFullMode ? " [FULL]" : "";
            client.player.sendMessage(TextHelper.literal("§7[Helper] Пробую продать за §6" + s.formatCurrency(total) + fullTag + "..."), false);
        } else {
            System.out.println("[AucHelper][Sell] Not in DB: id=" + Registries.ITEM.getId(held.getItem())
                    + " name='" + held.getName().getString()
                    + "' changes=" + ItemPreset.extractNormalizedChanges(held));
            client.player.sendMessage(TextHelper.literal("§c[Helper] Нет в базе!"), false);
        }
    }

    public static void saveHeldItem(double price, boolean isTotalPrice) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        ItemStack held = client.player.getMainHandStack();
        if (held.isEmpty()) {
            client.player.sendMessage(TextHelper.literal("§c[Helper] Возьмите предмет!"), false);
            return;
        }
        if (price <= 0) {
            client.player.sendMessage(TextHelper.literal("§c[Helper] Цена <= 0!"), false);
            return;
        }

        ItemPreset newPreset = new ItemPreset(held, price, isTotalPrice);
        ModState state = ModState.getInstance();
        state.itemDatabase.removeIf(p -> p.matches(held) || p.matchesAuctionLot(held));
        state.itemDatabase.add(newPreset);
        state.save();

        String type = isTotalPrice ? " (Общ)" : " (шт)";
        client.player.sendMessage(TextHelper.literal("§a[Helper] Сохранено: " + held.getName().getString() + type), false);
    }

    public static void saveHeldItem(double price) {
        ModState state = ModState.getInstance();
        boolean isTotal = state.mode == ModState.CalculationMode.TOTAL_PRICE;
        saveHeldItem(price, isTotal);
    }
}
