package com.auchelper.client;

public class Theme {
    // Palette v2.0 (Modern Dark Glass)
    // Window BG: #0F172A (95%) -> F2 alpha
    public int windowBackground = 0xF20F172A; 
    public int inputBackground = 0xFF020617;
    public int borderColor = 0xFF334155;
    
    public int textPrimary = 0xFFE2E8F0;
    public int textLabel = 0xFF64748B;
    
    public int accentBlue = 0xFF3B82F6;
    public int accentGold = 0xFFFBBF24;
    public int colorError = 0xFFEF4444;
    public int colorSuccess = 0xFF22C55E;
    
    // Buttons
    public int btnPrimary = 0xFF3B82F6;
    public int btnPrimaryHover = 0xFF2563EB;
    
    public int btnSecondary = 0xFF1E293B; // Slate-800
    public int btnSecondaryHover = 0xFF334155;

    public static Theme DARK = new Theme();
}
