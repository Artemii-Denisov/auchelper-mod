package com.auchelper.config;

import com.mojang.serialization.DynamicOps;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.ComponentChanges;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class ItemPreset {
    public String itemId;
    public String displayName;
    public double pricePerItem;
    public String priceInput; // Stores raw user input (e.g. "2m")
    public String nbtString; // Serialized ComponentChanges SNBT for 1.21.11
    public int x = 10;
    public int y = 100;
    public boolean isVisible = false; // Default: Hidden to prevent clutter
    public boolean isTotalPrice = false;

    // Auction min price tracking
    public double lastAuctionMinPerItem = -1;
    public double lastAuctionMinTotal = -1;
    public long lastAuctionUpdateTime = 0;

    private transient ItemStack cachedStack;
    private transient ComponentChanges cachedChanges;
    private transient boolean cachedWithRegistry = false;

    public ItemPreset(ItemStack stack, double price, boolean isTotalPrice) {
        this.itemId = Registries.ITEM.getId(stack.getItem()).toString();
        this.displayName = stack.getName().getString();
        this.pricePerItem = price;
        this.priceInput = (price % 1 == 0) ? String.format("%.0f", price) : String.valueOf(price);
        this.isTotalPrice = isTotalPrice;

        ComponentChanges changes = extractNormalizedChanges(stack);
        this.cachedChanges = changes;
        this.cachedWithRegistry = hasWorldRegistry();
        if (!changes.isEmpty()) {
            this.nbtString = ComponentChanges.CODEC.encodeStart(getNbtOps(), changes)
                    .result()
                    .map(NbtElement::toString)
                    .orElse(null);
        } else {
            this.nbtString = null;
        }
    }

    public ItemPreset(ItemStack stack, double price) {
        this(stack, price, false);
    }

    // For Gson
    public ItemPreset() {}

    public double getDisplayedAuctionMin() {
        if (isTotalPrice) {
            return lastAuctionMinTotal > 0 ? lastAuctionMinTotal : lastAuctionMinPerItem;
        }
        return lastAuctionMinPerItem > 0 ? lastAuctionMinPerItem : lastAuctionMinTotal;
    }

    public boolean hasAuctionMin() {
        return getDisplayedAuctionMin() > 0 && lastAuctionUpdateTime > 0;
    }

    private static boolean hasWorldRegistry() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client != null && client.world != null;
    }

    private static DynamicOps<NbtElement> getNbtOps() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.world != null) {
            return client.world.getRegistryManager().getOps(NbtOps.INSTANCE);
        }
        return NbtOps.INSTANCE;
    }

    public static boolean isDynamicPriceOrAuctionLore(String rawLine) {
        if (rawLine == null) return true;
        String clean = rawLine.replaceAll("§.", "").trim();
        if (clean.isEmpty()) return true;
        String lower = clean.toLowerCase(Locale.ROOT);

        // HolyWorld dynamic price tag in inventory/auction lore (e.g. "4 000¤", "Цена: 470 291¤")
        if (clean.contains("¤")) return true;
        if (lower.contains("продавец:") || lower.contains("истекает через:")
                || lower.contains("цена:") || lower.contains("цена за 1")
                || lower.contains("нажмите лкм") || lower.contains("нажмите пкм")
                || lower.contains("seller:") || lower.contains("expires")
                || lower.contains("price:") || lower.contains("стоимость:")) {
            return true;
        }
        return false;
    }

    public static ItemStack normalizeStack(ItemStack stack) {
        ItemStack copy = stack.copy();
        copy.remove(DataComponentTypes.DAMAGE);

        LoreComponent lore = copy.get(DataComponentTypes.LORE);
        if (lore != null && !lore.lines().isEmpty()) {
            List<Text> kept = new ArrayList<>();
            for (Text line : lore.lines()) {
                if (!isDynamicPriceOrAuctionLore(line.getString())) {
                    kept.add(line);
                }
            }
            if (kept.isEmpty()) {
                copy.remove(DataComponentTypes.LORE);
            } else if (kept.size() != lore.lines().size()) {
                copy.set(DataComponentTypes.LORE, new LoreComponent(kept));
            }
        }
        return copy;
    }

    public static ComponentChanges extractNormalizedChanges(ItemStack stack) {
        return normalizeStack(stack).getComponentChanges();
    }

    /**
     * Cleans legacy/dirty nbtString (e.g., containing HolyWorld dynamic "4 000¤" lore)
     * so previously duplicated presets become identical and deduplicatable.
     */
    public boolean normalizeStoredData() {
        if (nbtString == null || nbtString.isEmpty()) return false;
        // Fast check: if nbtString contains the dynamic coin symbol or auction lore, re-normalize via ItemStack
        if (nbtString.contains("¤") || nbtString.contains("Цена") || nbtString.contains("Продавец")) {
            try {
                Identifier id = Identifier.tryParse(itemId);
                if (id == null) return false;
                Item item = Registries.ITEM.get(id);
                ItemStack temp = new ItemStack(item);
                NbtCompound compound = StringNbtReader.readCompound(nbtString);
                ComponentChanges parsed = ComponentChanges.CODEC.parse(getNbtOps(), compound)
                        .result()
                        .orElse(ComponentChanges.EMPTY);
                if (!parsed.isEmpty()) {
                    temp.applyChanges(parsed);
                }
                ComponentChanges normalized = extractNormalizedChanges(temp);
                String newNbt = normalized.isEmpty() ? null :
                        ComponentChanges.CODEC.encodeStart(getNbtOps(), normalized)
                                .result()
                                .map(NbtElement::toString)
                                .orElse(null);
                boolean changed = !Objects.equals(this.nbtString, newNbt);
                this.nbtString = newNbt;
                this.cachedChanges = normalized;
                this.cachedStack = null;
                return changed;
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    public String getDeduplicationKey() {
        String id = itemId != null ? itemId : "";
        String nbt = nbtString != null ? nbtString : "";
        return id + "|" + nbt;
    }

    public ItemStack getStack() {
        if (cachedStack == null || (!cachedWithRegistry && hasWorldRegistry() && nbtString != null)) {
            Identifier id = Identifier.tryParse(itemId);
            Item item = id != null ? Registries.ITEM.get(id) : Registries.ITEM.get(Identifier.ofVanilla("air"));
            cachedStack = new ItemStack(item);
            ComponentChanges changes = getChanges();
            if (changes != null && !changes.isEmpty()) {
                cachedStack.applyChanges(changes);
            }
        }
        return cachedStack;
    }

    private ComponentChanges getChanges() {
        if (nbtString == null || nbtString.isEmpty()) {
            return ComponentChanges.EMPTY;
        }
        if (cachedChanges == null || (!cachedWithRegistry && hasWorldRegistry())) {
            try {
                NbtCompound compound = StringNbtReader.readCompound(nbtString);
                ComponentChanges parsed = ComponentChanges.CODEC.parse(getNbtOps(), compound)
                        .result()
                        .orElse(ComponentChanges.EMPTY);
                // Ensure normalized even if loaded from old config before normalizeStoredData ran
                if (!parsed.isEmpty()) {
                    Identifier id = Identifier.tryParse(itemId);
                    if (id != null) {
                        ItemStack temp = new ItemStack(Registries.ITEM.get(id));
                        temp.applyChanges(parsed);
                        parsed = extractNormalizedChanges(temp);
                    }
                }
                cachedChanges = parsed;
                cachedWithRegistry = hasWorldRegistry();
            } catch (Exception e) {
                cachedChanges = ComponentChanges.EMPTY;
            }
        }
        return cachedChanges;
    }

    public boolean matches(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String stackId = Registries.ITEM.getId(stack.getItem()).toString();
        if (!stackId.equals(this.itemId)) return false;

        ComponentChanges stackChanges = extractNormalizedChanges(stack);
        ComponentChanges presetChanges = getChanges();

        boolean stackEmpty = stackChanges == null || stackChanges.isEmpty();
        boolean presetEmpty = presetChanges == null || presetChanges.isEmpty();

        if (stackEmpty && presetEmpty) return true;
        return Objects.equals(presetChanges, stackChanges);
    }
}
