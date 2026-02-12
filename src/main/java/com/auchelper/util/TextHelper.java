package com.auchelper.util;

import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;

public class TextHelper {
    public static Text literal(String text) {
        return new LiteralText(text);
    }

    public static String formatK(double n) {
        if (n >= 1000000) return String.format("%.1fm", n/1000000.0).replace(",", ".");
        if (n >= 1000) return String.format("%.1fk", n/1000.0).replace(",", ".");
        return String.valueOf((int)n);
    }
}
