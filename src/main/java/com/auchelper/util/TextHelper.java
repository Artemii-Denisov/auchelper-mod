package com.auchelper.util;

import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;

public class TextHelper {
    public static Text literal(String text) {
        return new LiteralText(text);
    }
}
