package com.auchelper.client;

import com.auchelper.config.CustomBind;
import com.auchelper.config.ItemPreset;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ModState {
    private static ModState instance;
    private static final File CONFIG_FILE = FabricLoader.getInstance().getConfigDir().resolve("auchelper_v7.json").toFile();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public int x = 20, y = 20;
    public boolean isWindowVisible = true;
    public boolean isPinned = true;
    public boolean sniperEnabled = true;
    public boolean safeMode = true; // Default will be overwritten by A/B logic
    public String abGroup = "NONE"; // "SAFE" or "FAST"
    public boolean hudEditing = false;
    public boolean pvpMode = false;
    public boolean auctionHighlightEnabled = true;
    public boolean autoApplyMinPrice = false; // false = Только показ, true = Сразу в ценник
    public boolean favoritesOnly = false;
    public boolean sellFullMode = false; // true -> "/ah sell <price> full"
    public boolean auctionSoundEnabled = true;
    public boolean inventoryButtonsEnabled = true;
    public boolean hasCustomInvMenuPos = false;
    public int invMenuOffsetX = 0;
    public int invMenuOffsetY = -22;
    public float hudScale = 1.0f;
    public float invButtonScale = 1.0f;
    public int sortMode = 0; // 0: Default, 1: Favorites first, 2: Name A-Z, 3: Price desc, 4: Price asc
    public boolean auctionSettingsInitialized = true;
    public boolean v3SettingsInitialized = true;
    public String sellKeyName = "Y";
    public int sellKeyCode = 89; // GLFW_KEY_Y
    
    public String searchKeyName = "H"; // Default Search Key
    public int searchKeyCode = 72; // GLFW_KEY_H
    
    public String editHudKeyName = "Z"; // Default HUD Edit Key
    public int editHudKeyCode = 90; // GLFW_KEY_Z
    
    // 1. Open Auction (/ah)
    public String openAuctionKeyName = "NONE";
    public int openAuctionKeyCode = -1;
    
    // 2. Chat Search (/ah search )
    public String chatSearchKeyName = "PERIOD"; 
    public int chatSearchKeyCode = 46; 
    
    // 3. Smart Search (/ah search Item)
    public String smartSearchKeyName = "H";
    public int smartSearchKeyCode = 72; 
    
    // 4. Quick Sell (/ah sell )
    public String quickSellKeyName = "NONE";
    public int quickSellKeyCode = -1;
    
    public String toggleKeyName = "L_ALT";
    public int toggleKeyCode = 342; // GLFW_KEY_LEFT_ALT
    
    public int lastActiveTab = 0;

    public List<ItemPreset> itemDatabase = new ArrayList<>();
    public List<CustomBind> customBinds = new ArrayList<>();
    public boolean customBindsInitialized = false;
    
    public CalculationMode mode = CalculationMode.PER_ITEM;
    public String pricePerItemInput = "";
    public String quantityPerItemInput = "1";
    public String totalPriceInput = "";
    public String quantityTotalInput = "1";
    public String adjustmentInput = "5";
    public boolean adjustmentIsPercent = true;
    public String searchQuery = "";

    public transient int activeTab = 0; // 0: Calc, 1: Base, 2: Settings
    public transient String calcDisplay = "0";
    public transient double calcOperand = 0;
    public transient String calcOperator = null;
    public transient boolean calcResetOnNext = false;
    public transient int width = 250; 
    public transient int height = 200;

    public enum CalculationMode { PER_ITEM, TOTAL_PRICE }

    public static ModState getInstance() {
        if (instance == null) { instance = new ModState(); instance.load(); }
        return instance;
    }

    public void save() { try (FileWriter w = new FileWriter(CONFIG_FILE)) { GSON.toJson(this, w); } catch (Exception e) {} }
    public void load() {
        if (CONFIG_FILE.exists()) {
            try (FileReader r = new FileReader(CONFIG_FILE)) {
                ModState l = GSON.fromJson(r, ModState.class);
                if (l != null) {
                    this.x = l.x; this.y = l.y;
                    this.isWindowVisible = l.isWindowVisible;
                    this.isPinned = l.isPinned;
                    this.sniperEnabled = l.sniperEnabled;
                    this.safeMode = l.safeMode;
                    this.abGroup = l.abGroup != null ? l.abGroup : "LEGACY"; // Existing users get LEGACY
                    this.hudEditing = l.hudEditing;
                    this.pvpMode = l.pvpMode;
                    if (l.auctionSettingsInitialized) {
                        this.auctionHighlightEnabled = l.auctionHighlightEnabled;
                        this.autoApplyMinPrice = l.autoApplyMinPrice;
                        this.favoritesOnly = l.favoritesOnly;
                    } else {
                        this.auctionHighlightEnabled = true;
                        this.autoApplyMinPrice = false;
                        this.favoritesOnly = false;
                    }
                    this.auctionSettingsInitialized = true;
                    if (l.v3SettingsInitialized) {
                        this.sellFullMode = l.sellFullMode;
                        this.auctionSoundEnabled = l.auctionSoundEnabled;
                        this.inventoryButtonsEnabled = l.inventoryButtonsEnabled;
                        this.hasCustomInvMenuPos = l.hasCustomInvMenuPos;
                        this.invMenuOffsetX = l.invMenuOffsetX;
                        this.invMenuOffsetY = l.invMenuOffsetY;
                        this.hudScale = l.hudScale > 0.2f ? l.hudScale : 1.0f;
                        this.invButtonScale = l.invButtonScale > 0.2f ? l.invButtonScale : 1.0f;
                        this.sortMode = l.sortMode;
                    } else {
                        this.sellFullMode = false;
                        this.auctionSoundEnabled = true;
                        this.inventoryButtonsEnabled = true;
                        this.sortMode = 0;
                    }
                    this.v3SettingsInitialized = true;
                    this.sellKeyName = l.sellKeyName != null ? l.sellKeyName : "Y";
                    this.sellKeyCode = l.sellKeyCode != 0 ? l.sellKeyCode : 89;
                    this.searchKeyName = l.searchKeyName != null ? l.searchKeyName : "H";
                    this.searchKeyCode = l.searchKeyCode != 0 ? l.searchKeyCode : 72;
                    this.editHudKeyName = l.editHudKeyName != null ? l.editHudKeyName : "Z";
                    this.editHudKeyCode = l.editHudKeyCode != 0 ? l.editHudKeyCode : 90;
                    this.editHudKeyName = l.editHudKeyName != null ? l.editHudKeyName : "Z";
                    this.editHudKeyCode = l.editHudKeyCode != 0 ? l.editHudKeyCode : 90;
                    
                    this.openAuctionKeyName = l.openAuctionKeyName != null ? l.openAuctionKeyName : "NONE";
                    this.openAuctionKeyCode = l.openAuctionKeyCode;
                    
                    this.chatSearchKeyName = l.chatSearchKeyName != null ? l.chatSearchKeyName : "PERIOD";
                    this.chatSearchKeyCode = l.chatSearchKeyCode != 0 ? l.chatSearchKeyCode : 46;
                    
                    this.smartSearchKeyName = l.smartSearchKeyName != null ? l.smartSearchKeyName : "H";
                    this.smartSearchKeyCode = l.smartSearchKeyCode != 0 ? l.smartSearchKeyCode : 72;
                    
                    this.quickSellKeyName = l.quickSellKeyName != null ? l.quickSellKeyName : "NONE";
                    this.quickSellKeyCode = l.quickSellKeyCode;
                    
                    this.toggleKeyName = l.toggleKeyName != null ? l.toggleKeyName : "L_ALT";
                    this.toggleKeyCode = l.toggleKeyCode != 0 ? l.toggleKeyCode : 342;
                    this.lastActiveTab = l.lastActiveTab;
                    if (l.itemDatabase != null) this.itemDatabase = l.itemDatabase;
                    if (l.customBinds != null) this.customBinds = l.customBinds;
                    this.customBindsInitialized = l.customBindsInitialized;
                    if (!this.customBindsInitialized && this.customBinds.isEmpty()) {
                        this.customBinds.add(new CustomBind("/ah", "/ah", "minecraft:emerald", true, false));
                        this.customBindsInitialized = true;
                        this.save();
                    }
                    this.mode = l.mode; this.pricePerItemInput = l.pricePerItemInput;
                    if (deduplicateDatabase()) {
                        this.save();
                    }
                }
            } catch (Exception e) {}
        } else {
            // First Launch: Assign A/B Group
            boolean assignSafe = Math.random() < 0.5;
            this.safeMode = assignSafe;
            this.abGroup = assignSafe ? "SAFE_GROUP" : "FAST_GROUP";
            this.customBinds.add(new CustomBind("/ah", "/ah", "minecraft:emerald", true, false));
            this.customBindsInitialized = true;
            System.out.println("[AucHelper] First Launch detected. Assigned A/B Group: " + this.abGroup + " (SafeMode=" + this.safeMode + ")");
            this.save();
        }
    }

    public long getSellPrice() {
        try {
            if (mode == CalculationMode.PER_ITEM) return Math.round(parseNumber(pricePerItemInput) * parseInt(quantityPerItemInput));
            return Math.round(parseNumber(totalPriceInput));
        } catch (Exception e) { return 0; }
    }
    
    public double getPricePerItem() {
        if (mode == CalculationMode.PER_ITEM) return parseNumber(pricePerItemInput);
        double t = parseNumber(totalPriceInput); int q = parseInt(quantityTotalInput);
        return q == 0 ? 0 : t / q;
    }

    public void applyAdjustment(int sign) {
        long cur = getSellPrice();
        double val = parseNumber(adjustmentInput);
        double delta = adjustmentIsPercent ? cur * (val / 100.0) : val;
        double next = Math.max(0, cur + (delta * sign));
        if (mode == CalculationMode.TOTAL_PRICE) totalPriceInput = formatInput(next);
        else { int q = parseInt(quantityPerItemInput); if (q > 0) pricePerItemInput = formatInput(next / q); }
    }

    public String formatInput(double val) { return val % 1 == 0 ? String.format("%.0f", val) : String.format("%.2f", val).replace(",", "."); }
    
    // SAFE FORMATTER (No NBSP)
    public String formatCurrency(long number) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        symbols.setGroupingSeparator(' '); // ASCII 32
        DecimalFormat formatter = new DecimalFormat("#,###", symbols);
        return formatter.format(number);
    }

    public double parseNumber(String s) {
        if (s == null || s.isEmpty()) return 0;
        // Remove ALL whitespace (including NBSP \u00A0 and others)
        String v = s.toLowerCase().trim().replaceAll("\\s+", "").replace("\u00A0", "").replace(",", ".");
        v = v.replace("к", "k").replace("м", "m");
        double mul = 1;
        if (v.endsWith("kk")) { mul = 1000000; v = v.substring(0, v.length()-2); }
        else if (v.endsWith("k")) { mul = 1000; v = v.substring(0, v.length()-1); }
        else if (v.endsWith("m")) { mul = 1000000; v = v.substring(0, v.length()-1); }
        try { return Double.parseDouble(v) * mul; } catch (Exception e) { 
            System.err.println("[AucHelper] Failed to parse number: '" + s + "' -> '" + v + "'");
            return 0; 
        }
    }

    public int parseInt(String s) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 1; } }
    public String formatSellCommand(long price) { return "/ah sell " + price + (sellFullMode ? " full" : ""); }
    public void copyToClipboard(String t) { MinecraftClient.getInstance().keyboard.setClipboard(t); }
    public ItemPreset getMatchingPreset(ItemStack stack) {
        for (ItemPreset p : itemDatabase) {
            if (p.matches(stack)) return p;
        }
        for (ItemPreset p : itemDatabase) {
            if (p.matchesAuctionLot(stack)) return p;
        }
        return null;
    }

    public boolean deduplicateDatabase() {
        boolean changed = false;
        java.util.LinkedHashMap<String, ItemPreset> unique = new java.util.LinkedHashMap<>();
        for (ItemPreset p : itemDatabase) {
            if (p == null) { changed = true; continue; }
            if (p.normalizeStoredData()) changed = true;
            String key = p.getDeduplicationKey();
            if (unique.containsKey(key)) {
                // Keep the newer/later entry (override with latest price while preserving visibility/pos if set)
                ItemPreset prev = unique.get(key);
                if (!p.isVisible && prev.isVisible) {
                    p.isVisible = true;
                    p.x = prev.x;
                    p.y = prev.y;
                }
                if (prev.isFavorite) {
                    p.isFavorite = true;
                }
                unique.put(key, p);
                changed = true;
            } else {
                unique.put(key, p);
            }
        }
        if (changed) {
            itemDatabase = new ArrayList<>(unique.values());
        }
        return changed;
    }
}
