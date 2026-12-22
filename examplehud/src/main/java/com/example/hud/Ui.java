package com.example.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/** Draws text with the Inter font (assets/examplehud/font/inter.json). */
public final class Ui {

    private static final Style INTER = Style.EMPTY.withFont(
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("examplehud", "inter")));

    private Ui() {}

    public static Component c(String s) {
        return Component.literal(s).withStyle(INTER);
    }

    public static int width(Font font, String s) {
        return font.width(c(s));
    }

    public static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color, boolean shadow) {
        g.text(font, c(s), x, y, color, shadow);
    }
}
