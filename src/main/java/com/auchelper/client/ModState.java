package com.auchelper.client;

public class ModState {
    private static ModState instance;

    // Window State
    public boolean isPinned = true;
    public int x = 20;
    public int y = 20;
    public int width = 200;
    public int height = 210; // Slightly reduced height

    // Logic State
    public CalculationMode mode = CalculationMode.PER_ITEM;
    public String pricePerItemInput = "";
    public String quantityPerItemInput = "64";
    
    // Calculator
    public String calcDisplay = "0";
    public double calcOperand = 0;
    public String calcOperator = null;
    public boolean calcResetOnNext = false;

    public enum CalculationMode {
        PER_ITEM,
        // Future modes can be added here
        TOTAL_PRICE
    }

    public static ModState getInstance() {
        if (instance == null) {
            instance = new ModState();
        }
        return instance;
    }
    
    public long getResultPrice() {
        try {
            // Default calculation: Price * Qty
            double price = parseNumber(pricePerItemInput);
            int qty = parseInt(quantityPerItemInput);
            return Math.round(price * qty);
        } catch (Exception e) {
            return 0;
        }
    }

    public double parseNumber(String input) {
        if (input == null || input.trim().isEmpty()) return 0;
        // Normalize: replace 'к' with 'k', ',' with '.'
        String val = input.toLowerCase().trim()
                .replace(" ", "")
                .replace(",", ".")
                .replace("к", "k")
                .replace("м", "m");
        
        double multiplier = 1;
        if (val.endsWith("k")) { 
            multiplier = 1000; 
            val = val.substring(0, val.length() - 1); 
        } else if (val.endsWith("kk")) { 
            multiplier = 1000000; 
            val = val.substring(0, val.length() - 2); 
        } else if (val.endsWith("m")) { 
            multiplier = 1000000; 
            val = val.substring(0, val.length() - 1); 
        }
        
        try {
            return Double.parseDouble(val) * multiplier;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
    
    public int parseInt(String input) {
        try {
            return Integer.parseInt(input.trim());
        } catch (Exception e) {
            return 0;
        }
    }
}