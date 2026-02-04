package com.auchelper.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;

public class ModState {
    private static ModState instance;
    private static final File CONFIG_FILE = FabricLoader.getInstance().getConfigDir().resolve("auchelper_config.json").toFile();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // --- Persisted Fields ---
    public boolean isPinned = true;
    public boolean isCollapsed = false;
    public boolean isWindowVisible = true; 
    
    public int x = 20;
    public int y = 20;
    public int width = 200; // Вернул
    public int height = 260; // Вернул
    
    public CalculationMode mode = CalculationMode.PER_ITEM;
    public String pricePerItemInput = "";
    public String quantityPerItemInput = "64";
    public String totalPriceInput = "";
    public String quantityTotalInput = "1";
    public String adjustmentInput = "";
    public boolean adjustmentIsPercent = true;

    // --- Runtime Only ---
    public transient boolean isSettingsOpen = false;
    public transient String calcDisplay = "0";
    public transient double calcOperand = 0;
    public transient String calcOperator = null;
    public transient boolean calcResetOnNext = false;
    public transient net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();

    public enum CalculationMode {
        PER_ITEM,
        TOTAL_PRICE
    }

    public static ModState getInstance() {
        if (instance == null) {
            instance = new ModState();
            instance.load();
        }
        return instance;
    }
    
    public void save() {
        try (FileWriter writer = new FileWriter(CONFIG_FILE)) {
            GSON.toJson(this, writer);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    
    public void load() {
        if (CONFIG_FILE.exists()) {
            try (FileReader reader = new FileReader(CONFIG_FILE)) {
                ModState loaded = GSON.fromJson(reader, ModState.class);
                if (loaded != null) {
                    this.isPinned = loaded.isPinned;
                    this.isCollapsed = loaded.isCollapsed;
                    this.isWindowVisible = loaded.isWindowVisible;
                    this.x = loaded.x;
                    this.y = loaded.y;
                    this.width = loaded.width; // Restore size
                    this.height = loaded.height;
                    this.mode = loaded.mode;
                    this.pricePerItemInput = loaded.pricePerItemInput;
                    this.quantityPerItemInput = loaded.quantityPerItemInput;
                    this.totalPriceInput = loaded.totalPriceInput;
                    this.quantityTotalInput = loaded.quantityTotalInput;
                    this.adjustmentInput = loaded.adjustmentInput;
                    this.adjustmentIsPercent = loaded.adjustmentIsPercent;
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
    
    public long getSellPrice() {
        try {
            if (mode == CalculationMode.PER_ITEM) {
                return Math.round(parseNumber(pricePerItemInput) * parseInt(quantityPerItemInput));
            } else {
                return Math.round(parseNumber(totalPriceInput));
            }
        } catch (Exception e) { return 0; }
    }
    
    public void applyAdjustment(int sign) {
        try {
            double currentTotal = getSellPrice();
            double val = parseNumber(adjustmentInput);
            double delta;
            if (adjustmentIsPercent) delta = currentTotal * (val / 100.0);
            else delta = val;
            
            double newTotal = currentTotal + (delta * sign);
            if (newTotal < 0) newTotal = 0;

            if (mode == CalculationMode.TOTAL_PRICE) {
                totalPriceInput = formatInput(newTotal);
            } else {
                int qty = parseInt(quantityPerItemInput);
                if (qty > 0) pricePerItemInput = formatInput(newTotal / qty);
            }
        } catch (Exception e) {}
    }

    private String formatInput(double val) {
        if (val % 1 == 0) return String.format("%.0f", val);
        return String.format("%.2f", val).replace(",", ".");
    }

    public double parseNumber(String input) {
        if (input == null || input.trim().isEmpty()) return 0;
        String val = input.toLowerCase().trim().replace(" ", "").replace(",", ".");
        val = val.replace("к", "k").replace("м", "m");
        double mul = 1;
        if (val.endsWith("kk")) { mul = 1000000; val = val.substring(0, val.length()-2); }
        else if (val.endsWith("k")) { mul = 1000; val = val.substring(0, val.length()-1); }
        else if (val.endsWith("m")) { mul = 1000000; val = val.substring(0, val.length()-1); }
        try { return Double.parseDouble(val) * mul; } catch (Exception e) { return 0; }
    }
    
    public int parseInt(String input) {
        try { return Integer.parseInt(input.trim()); } catch (Exception e) { return 0; }
    }
    
    public void copyToClipboard(String text) {
        if (client.keyboard != null) {
            client.keyboard.setClipboard(text);
        }
    }
}
