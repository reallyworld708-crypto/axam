package com.example.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Extra HUD elements. Display only: they show information and do not act for you. */
public final class HudExtras {

    private static final int BG = 0x90000000;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    private HudExtras() {}

    public static void render(GuiGraphicsExtractor g, Font font, Minecraft mc, int sw, int sh) {
        if (VisualHud26.KEYSTROKES.enabled) keystrokes(g, font, mc, sw, sh);
        if (VisualHud26.EFFECTS.enabled) effects(g, font, mc);
        if (VisualHud26.TARGET.enabled) target(g, font, mc, sw, sh);
        if (VisualHud26.CLOCK.enabled) clock(g, font, sw);
    }

    // ---------- Keystrokes ----------

    private static void keystrokes(GuiGraphicsExtractor g, Font font, Minecraft mc, int sw, int sh) {
        int x = sw - 68;
        int y = sh - 66;

        key(g, font, "W", x + 22, y, 20, 20, mc.options.keyUp.isDown());
        key(g, font, "A", x, y + 22, 20, 20, mc.options.keyLeft.isDown());
        key(g, font, "S", x + 22, y + 22, 20, 20, mc.options.keyDown.isDown());
        key(g, font, "D", x + 44, y + 22, 20, 20, mc.options.keyRight.isDown());
        key(g, font, "SPACE", x, y + 44, 64, 14, mc.options.keyJump.isDown());
    }

    private static void key(GuiGraphicsExtractor g, Font font, String label, int x, int y, int w, int h, boolean down) {
        g.fill(x, y, x + w, y + h, down ? 0xC0FFFFFF : BG);
        int tw = Ui.width(font, label);
        Ui.text(g, font, label, x + (w - tw) / 2, y + (h - 8) / 2, down ? 0xFF101010 : 0xFFFFFFFF, false);
    }

    // ---------- Potion effects ----------

    private static void effects(GuiGraphicsExtractor g, Font font, Minecraft mc) {
        if (mc.player == null) return;

        int y = 22;
        for (MobEffectInstance e : mc.player.getActiveEffects()) {
            String name = e.getEffect().value().getDisplayName().getString();
            int level = e.getAmplifier() + 1;
            int secs = e.getDuration() / 20;
            String time = e.isInfiniteDuration() ? "inf" : String.format("%d:%02d", secs / 60, secs % 60);
            String line = name + (level > 1 ? " " + level : "") + "  " + time;

            int w = Ui.width(font, line) + 8;
            g.fill(4, y, 4 + w, y + 12, BG);
            g.fill(4, y, 5, y + 12, 0xFFFFFFFF);
            int color = !e.isInfiniteDuration() && secs < 10 ? 0xFFFF6666 : 0xFFFFFFFF;
            Ui.text(g, font, line, 8, y + 2, color, true);
            y += 13;
        }
    }

    // ---------- Target HUD ----------

    private static void target(GuiGraphicsExtractor g, Font font, Minecraft mc, int sw, int sh) {
        Entity looked = mc.crosshairPickEntity;
        if (!(looked instanceof LivingEntity target) || !target.isAlive()) return;

        float hp = target.getHealth();
        float max = Math.max(1f, target.getMaxHealth());
        float ratio = Math.max(0f, Math.min(1f, hp / max));

        int w = 110;
        int x = sw / 2 + 18;
        int y = sh / 2 - 16;

        g.fill(x, y, x + w, y + 28, BG);
        Ui.text(g, font, target.getName().getString(), x + 6, y + 4, 0xFFFFFFFF, true);

        String hpText = String.format("%.1f / %.0f", hp, max);
        Ui.text(g, font, hpText, x + w - 6 - Ui.width(font, hpText), y + 4, 0xFFAAAAAA, false);

        g.fill(x + 6, y + 18, x + w - 6, y + 22, 0xFF2A2A2E);
        int color = ratio > 0.6f ? 0xFF55DD66 : ratio > 0.3f ? 0xFFFFCC44 : 0xFFFF5555;
        g.fill(x + 6, y + 18, x + 6 + Math.round((w - 12) * ratio), y + 22, color);
    }

    // ---------- Clock ----------

    private static void clock(GuiGraphicsExtractor g, Font font, int sw) {
        String t = LocalTime.now().format(CLOCK);
        int w = Ui.width(font, t) + 12;
        int x = sw / 2 - w / 2;
        g.fill(x, 4, x + w, 16, BG);
        Ui.text(g, font, t, x + 6, 6, 0xFFFFFFFF, true);
    }
}
