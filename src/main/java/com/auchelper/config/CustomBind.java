package com.auchelper.config;

import net.minecraft.client.util.InputUtil;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

public class CustomBind {
    public static final String[] PRESET_ICONS = {
        "minecraft:emerald",
        "minecraft:red_bed",
        "minecraft:ender_chest",
        "minecraft:compass",
        "minecraft:nether_star",
        "minecraft:totem_of_undying",
        "minecraft:golden_apple",
        "minecraft:chest",
        "minecraft:diamond_sword",
        "minecraft:diamond",
        "minecraft:ender_pearl",
        "minecraft:firework_rocket"
    };

    public String label = "Home";
    public String command = "/home";
    public String iconItemId = "minecraft:red_bed";
    public int keyCode = -1; // GLFW key or mouse button, -1 = unbound
    public boolean isMouseKey = false;
    public boolean showInInventory = true;
    public boolean showOnHud = false;
    public int x = 20;
    public int y = 60;
    public boolean hasCustomInvPos = false;
    public int invOffsetX = 0;
    public int invOffsetY = -22;

    private transient ItemStack cachedIcon;
    private transient String cachedIconId;
    public transient boolean wasPressed = false;
    public transient long lastTriggered = 0;

    public CustomBind() {}

    public CustomBind(String label, String command, String iconItemId, boolean showInInventory, boolean showOnHud) {
        this.label = label;
        this.command = command;
        this.iconItemId = iconItemId;
        this.showInInventory = showInInventory;
        this.showOnHud = showOnHud;
    }

    public ItemStack getIconStack() {
        if (cachedIcon == null || cachedIconId == null || !cachedIconId.equals(iconItemId)) {
            Identifier id = iconItemId != null ? Identifier.tryParse(iconItemId) : null;
            Item item = id != null ? Registries.ITEM.get(id) : Registries.ITEM.get(Identifier.ofVanilla("paper"));
            cachedIcon = new ItemStack(item);
            cachedIconId = iconItemId;
        }
        return cachedIcon;
    }

    public void cyclePresetIcon() {
        int idx = 0;
        for (int i = 0; i < PRESET_ICONS.length; i++) {
            if (PRESET_ICONS[i].equals(this.iconItemId)) {
                idx = (i + 1) % PRESET_ICONS.length;
                break;
            }
        }
        this.iconItemId = PRESET_ICONS[idx];
        this.cachedIcon = null;
    }

    public String getKeyDisplayName() {
        if (keyCode == -1) return "Нет";
        try {
            InputUtil.Key key = isMouseKey
                    ? InputUtil.Type.MOUSE.createFromCode(keyCode)
                    : InputUtil.Type.KEYSYM.createFromCode(keyCode);
            String s = key.getLocalizedText().getString().toUpperCase();
            if (s.startsWith("MOUSE BUTTON ")) return "M" + s.substring(13);
            if (s.length() > 6) return s.substring(0, 6);
            return s;
        } catch (Exception e) {
            return "K" + keyCode;
        }
    }
}
