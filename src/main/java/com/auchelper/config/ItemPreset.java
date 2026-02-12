package com.auchelper.config;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.util.Identifier;
import net.minecraft.util.registry.Registry;

import java.util.Objects;

public class ItemPreset {
    public String itemId;
    public String displayName;
    public double pricePerItem;
    public String priceInput; // Stores raw user input (e.g. "2m")
    // Мы не храним NBT целиком в JSON (слишком сложно для десериализации), 
    // но можем хранить хэш или ключевые теги. Для простоты пока храним ID.
    // В идеале: сериализовать NBT в строку.
    public String nbtString; 
    public int x = 10;
    public int y = 100;
    public boolean isVisible = false; // Default: Hidden to prevent clutter
    public boolean isTotalPrice = false;
    
    private transient ItemStack cachedStack;
    private transient NbtCompound cachedTag;

    public ItemPreset(ItemStack stack, double price, boolean isTotalPrice) {
        this.itemId = Registry.ITEM.getId(stack.getItem()).toString();
        this.displayName = stack.getName().getString();
        this.pricePerItem = price;
        this.priceInput = (price % 1 == 0) ? String.format("%.0f", price) : String.valueOf(price);
        this.nbtString = stack.hasTag() ? stack.getTag().toString() : null;
        this.isTotalPrice = isTotalPrice;
    }

    public ItemPreset(ItemStack stack, double price) {
        this(stack, price, false);
    }

    // Для Gson
    public ItemPreset() {}
    
    public ItemStack getStack() {
        if (cachedStack == null) {
            Item item = Registry.ITEM.get(new Identifier(itemId));
            cachedStack = new ItemStack(item);
            if (nbtString != null && !nbtString.isEmpty()) {
                try {
                    cachedStack.setTag(StringNbtReader.parse(nbtString));
                } catch (Exception e) { }
            }
        }
        return cachedStack;
    }
    
    private NbtCompound getTag() {
        if (cachedTag == null && nbtString != null) {
            try {
                cachedTag = StringNbtReader.parse(nbtString);
                cachedTag.remove("Damage");
            } catch (Exception e) { }
        }
        return cachedTag;
    }

    public boolean matches(ItemStack stack) {
        if (stack.isEmpty()) return false;
        String stackId = Registry.ITEM.getId(stack.getItem()).toString();
        if (!stackId.equals(this.itemId)) return false;

        // NBT Check (Ignore Durability/Damage)
        NbtCompound stackTag = stack.hasTag() ? stack.getTag().copy() : null;
        if (stackTag != null) stackTag.remove("Damage");

        NbtCompound presetTag = getTag();

        boolean stackEmpty = stackTag == null || stackTag.isEmpty();
        boolean presetEmpty = presetTag == null || presetTag.isEmpty();

        if (stackEmpty && presetEmpty) return true;
        return Objects.equals(presetTag, stackTag);
    }
}
