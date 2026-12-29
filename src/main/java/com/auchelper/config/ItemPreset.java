package com.auchelper.config;

import com.mojang.serialization.DynamicOps;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.ComponentChanges;
import net.minecraft.component.ComponentType;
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
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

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
    public boolean isFavorite = false;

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

    @SuppressWarnings("unchecked")
    private static <T> void copyPatchEntry(ComponentChanges.Builder builder, ComponentType<T> type, Optional<?> value) {
        if (value.isPresent()) {
            builder.add(type, (T) value.get());
        } else {
            builder.remove(type);
        }
    }

    public static ComponentChanges normalizeChanges(ComponentChanges raw) {
        if (raw == null || raw.isEmpty()) return ComponentChanges.EMPTY;
        ComponentChanges.Builder builder = ComponentChanges.builder();
        for (Map.Entry<ComponentType<?>, Optional<?>> entry : raw.entrySet()) {
            ComponentType<?> type = entry.getKey();
            if (type == DataComponentTypes.DAMAGE) continue;
            if (type == DataComponentTypes.LORE) {
                Optional<?> val = entry.getValue();
                if (val.isPresent() && val.get() instanceof LoreComponent lore) {
                    List<Text> kept = new ArrayList<>();
                    for (Text line : lore.lines()) {
                        if (!isDynamicPriceOrAuctionLore(line.getString())) {
                            kept.add(line);
                        }
                    }
                    if (!kept.isEmpty()) {
                        builder.add(DataComponentTypes.LORE, new LoreComponent(kept));
                    }
                }
                // Omit LORE patch if empty or removed so "!minecraft:lore" is never written
                continue;
            }
            copyPatchEntry(builder, type, entry.getValue());
        }
        return builder.build();
    }

    public static ComponentChanges extractNormalizedChanges(ItemStack stack) {
        return normalizeChanges(stack.getComponentChanges());
    }

    /**
     * Cleans legacy/dirty nbtString (e.g., containing HolyWorld dynamic "4 000¤" lore
     * or negative "!minecraft:lore" patches) so presets match cleanly with held items.
     */
    public boolean normalizeStoredData() {
        if (nbtString == null || nbtString.isEmpty()) return false;
        if (nbtString.contains("¤") || nbtString.contains("Цена") || nbtString.contains("Продавец")
                || nbtString.contains("!minecraft:lore") || nbtString.contains("!minecraft:damage")) {
            try {
                NbtCompound compound = StringNbtReader.readCompound(nbtString);
                ComponentChanges parsed = ComponentChanges.CODEC.parse(getNbtOps(), compound)
                        .result()
                        .orElse(ComponentChanges.EMPTY);
                ComponentChanges normalized = normalizeChanges(parsed);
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
                cachedChanges = normalizeChanges(parsed);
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

    /**
     * Relaxed matching for items displayed inside /ah chest GUIs.
     * Auction plugins often attach extra components (e.g., firework flight_duration or internal tags).
     * - Plain presets (no custom_name and no custom_data) match any auction lot of the same itemId
     *   that also has no custom_name.
     * - Custom presets (like HolyWorld custom items) match by itemId + custom_name (stripped of formatting).
     */
    public boolean matchesAuctionLot(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String stackId = Registries.ITEM.getId(stack.getItem()).toString();
        if (!stackId.equals(this.itemId)) return false;

        if (matches(stack)) return true;

        ItemStack presetStack = getStack();

        // Potions must match potion contents (e.g. invisibility vs strength)
        if (!Objects.equals(presetStack.get(DataComponentTypes.POTION_CONTENTS), stack.get(DataComponentTypes.POTION_CONTENTS))) {
            return false;
        }

        // Custom Bukkit/HolyWorld items (e.g. SnowBall, C4, eggkeeper) — fast-path if custom_data matches exactly
        var presetCustomData = presetStack.get(DataComponentTypes.CUSTOM_DATA);
        var lotCustomData = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (presetCustomData != null && lotCustomData != null && Objects.equals(presetCustomData, lotCustomData)) {
            return true;
        }

        // Compare custom_name or item_name (stripped of color codes/formatting differences)
        Text presetName = presetStack.get(DataComponentTypes.CUSTOM_NAME);
        if (presetName == null) presetName = presetStack.get(DataComponentTypes.ITEM_NAME);
        Text lotName = stack.get(DataComponentTypes.CUSTOM_NAME);
        if (lotName == null) lotName = stack.get(DataComponentTypes.ITEM_NAME);

        boolean presetHasCustomName = presetStack.get(DataComponentTypes.CUSTOM_NAME) != null
                || presetStack.get(DataComponentTypes.ITEM_NAME) != null;
        boolean lotHasCustomName = stack.get(DataComponentTypes.CUSTOM_NAME) != null
                || stack.get(DataComponentTypes.ITEM_NAME) != null;

        if (presetHasCustomName) {
            if (!lotHasCustomName || presetName == null || lotName == null) return false;
            String pName = presetName.getString().replaceAll("§.", "").trim();
            String lName = lotName.getString().replaceAll("§.", "").trim();
            return pName.equalsIgnoreCase(lName);
        }

        if (presetCustomData == null) {
            // Plain vanilla item: match as long as the other stack isn't a custom-named/custom-data item
            return !lotHasCustomName && lotCustomData == null;
        }

        // Fallback: displayName comparison
        String pDisp = this.displayName != null ? this.displayName.replaceAll("§.", "").trim() : "";
        String lDisp = stack.getName().getString().replaceAll("§.", "").trim();
        return !pDisp.isEmpty() && pDisp.equalsIgnoreCase(lDisp);
    }
}
