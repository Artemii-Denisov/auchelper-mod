package com.auchelper.core;

import com.auchelper.client.ModState;
import com.auchelper.client.ToastManager;
import com.auchelper.config.ItemPreset;
import com.auchelper.util.TextHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;

import java.util.Optional;

public class SniperManager {
    
    public static void trySellHeldItem() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        ItemStack held = client.player.getMainHandStack();
        if (held.isEmpty()) return;
        
        Optional<ItemPreset> preset = ModState.getInstance().itemDatabase.stream().filter(p -> p.matches(held)).findFirst();
        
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
            
            String command = "/ah sell " + total;
            ModState s = ModState.getInstance();
            
            if (s.safeMode) {
                // Safe Mode: Delay + Emulation
                client.openScreen(new com.auchelper.client.SafeCommandScreen(command));
            } else {
                // Fast Mode: Instant
                client.player.sendChatMessage(command);
            }
            
            client.player.sendMessage(TextHelper.literal("§7[Helper] Пробую продать за §6" + ModState.getInstance().formatCurrency(total) + "..."), false);
        } else {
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
        state.itemDatabase.removeIf(p -> p.matches(held));
        state.itemDatabase.add(newPreset);
        state.save();
        
        String type = isTotalPrice ? " (Общ)" : " (шт)";
        client.player.sendMessage(TextHelper.literal("§a[Helper] Сохранено: " + held.getName().getString() + type), false);
    }
    
    public static void saveHeldItem(double price) {
        // Backwards compatibility, default to PER_ITEM logic from ModState mode is handled in caller usually, 
        // but let's assume PER_ITEM if not specified to be safe, or check state.
        // Actually, caller should pass the state.
        ModState state = ModState.getInstance();
        boolean isTotal = state.mode == ModState.CalculationMode.TOTAL_PRICE;
        saveHeldItem(price, isTotal);
    }
}