package com.auchelper.config;

import java.util.ArrayList;
import java.util.List;

public class ModConfig {
    // Window Settings
    public int windowX = 20;
    public int windowY = 20;
    public boolean isPinned = true;
    public boolean isCollapsed = false;
    public boolean isSniperModeEnabled = true; // Safety Switch

    // Keybinds (Custom storage if needed, mainly relying on MC options)
    // ...

    // Database
    public List<ItemPreset> itemDatabase = new ArrayList<>();

    // Visuals
    public float scale = 1.0f; // Global scale factor
}
