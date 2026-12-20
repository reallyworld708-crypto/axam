package com.example.hud;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;

/**
 * Combo counter (display only). Counts your hits in a row; resets when you get hit
 * or when 3 seconds pass without a hit. It does not attack or aim for you.
 */
public final class ComboCounter {

    private static final int TIMEOUT = 60; // ticks (3 s)
    private static final int MIN_GAP = 5;  // ignore spam-clicks closer than this

    private static int combo = 0;
    private static int best = 0;
    private static int lastHitTick = 0;
    private static int tick = 0;
    private static int prevHurt = 0;

    private ComboCounter() {}

    public static void init() {
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            Minecraft mc = Minecraft.getInstance();
            if (level.isClientSide()
                    && player == mc.player
                    && entity instanceof LivingEntity
                    && VisualHud26.COMBO.enabled) {
                onHit();
            }
            return InteractionResult.PASS;
        });
    }

    private static void onHit() {
        if (combo > 0 && tick - lastHitTick < MIN_GAP) return;
        combo++;
        best = Math.max(best, combo);
        lastHitTick = tick;
    }

    public static void tick(Minecraft mc) {
        tick++;
        if (mc.player == null) {
            combo = 0;
            return;
        }

        int hurt = mc.player.hurtTime;
        if (hurt > prevHurt) combo = 0; // you got hit
        prevHurt = hurt;

        if (combo > 0 && tick - lastHitTick > TIMEOUT) combo = 0;
    }

    public static void render(GuiGraphicsExtractor g, Font font, int sw, int sh) {
        if (!VisualHud26.COMBO.enabled || combo == 0) return;

        String text = "Combo x" + combo;
        int w = Ui.width(font, text) + 12;
        int x = sw / 2 - w / 2;
        int y = sh / 2 + 22;

        int color = combo < 5 ? 0xFFFFFFFF
                : combo < 10 ? 0xFFFFDD55
                : combo < 20 ? 0xFFFF9933
                : 0xFFFF5555;

        g.fill(x, y, x + w, y + 14, 0x90000000);
        Ui.text(g, font, text, x + 6, y + 3, color, true);

        // time left before the combo expires
        float left = 1f - (tick - lastHitTick) / (float) TIMEOUT;
        int barW = Math.max(0, Math.round(w * left));
        g.fill(x, y + 14, x + barW, y + 16, color);

        String bestText = "Best: " + best;
        Ui.text(g, font, bestText, sw / 2 - Ui.width(font, bestText) / 2, y + 20, 0xFFAAAAAA, true);
    }
}
