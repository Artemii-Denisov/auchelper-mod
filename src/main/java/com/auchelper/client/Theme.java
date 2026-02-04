package com.auchelper.client;

public class Theme {
    // Цвета из ТЗ (Slate Palette)
    public int windowBackground = 0xD91E293B; // #1E293B (RGB 30,41,59) + ~85% opacity (D9 hex)
    public int borderColor = 0xFF475569;      // #475569
    
    public int headerBackground = 0xFF0F172A; // Чуть темнее для контраста (или тот же Slate-900)
    
    public int textColor = 0xFFE2E8F0;        // #E2E8F0
    public int textSecondaryColor = 0xFF94A3B8; // Slate-400
    public int accentColor = 0xFF3B82F6;      // #3B82F6 (Primary Blue)
    
    // Кнопки
    public int btnPrimary = 0xFF3B82F6;       // #3B82F6
    public int btnPrimaryHover = 0xFF2563EB;  // #2563EB
    
    public int btnSecondary = 0xFF475569;     // #475569
    public int btnSecondaryHover = 0xFF64748B;// #64748B
    
    public int inputBackground = 0xFF0F172A;  // Темный фон полей

    public static Theme DARK = new Theme();
}