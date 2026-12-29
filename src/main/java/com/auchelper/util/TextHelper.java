package com.auchelper.util;

import net.minecraft.text.MutableText;
import net.minecraft.text.Text;

public class TextHelper {
    public static MutableText literal(String text) {
        return Text.literal(text);
    }

    public static String formatK(double n) {
        if (n >= 1000000) return String.format("%.1fm", n / 1000000.0).replace(",", ".");
        if (n >= 1000) return String.format("%.1fk", n / 1000.0).replace(",", ".");
        return String.valueOf((int) n);
    }
}
