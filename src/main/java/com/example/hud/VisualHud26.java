package com.example.hud;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * HUD: watermark, animated module list, coordinates, FPS.
 * Modules: Auto Sprint, Weather (menu on Right Shift).
 * Minecraft 26.2, Fabric, Mojang names, Java 25.
 */
public class VisualHud26 implements ClientModInitializer {

    public static class Module {
        public final String name;
        public boolean enabled;
        float anim; // 0..1

        public Module(String name, boolean enabled) {
            this.name = name;
            this.enabled = enabled;
        }

        public String label() {
            return name;
        }

        public boolean isOn() {
            return enabled;
        }
    }

    public static final Module SPRINT = new Module("Sprint", true);

    public static final Module WEATHER = new Module("Weather", false) {
        @Override
        public String label() {
            return "Weather: " + WeatherEffects.label();
        }

        @Override
        public boolean isOn() {
            return WeatherEffects.anyOn();
        }
    };

    public static final Module COMBO = new Module("Combo", true);

    // HUD parts (toggled in the menu, not shown in the module list)
    public static final Module WATERMARK = new Module("Watermark", true);
    public static final Module ARRAYLIST = new Module("Module list", true);
    public static final Module INFO = new Module("Coordinates and FPS", true);
    public static final Module KEYSTROKES = new Module("Keystrokes", true);
    public static final Module EFFECTS = new Module("Potion effects", true);
    public static final Module TARGET = new Module("Target HUD", true);
    public static final Module CLOCK = new Module("Clock", true);

    public static final List<Module> MODULES = new ArrayList<>(List.of(SPRINT, COMBO, WEATHER));

    private static final int BG = 0x90000000;

    private static KeyMapping openWeatherMenu;
    private static boolean sprintHeldByMod = false;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("examplehud", "main"));
        openWeatherMenu = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.examplehud.weather_menu",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_RSHIFT,
                category));

        ClientTickEvents.END_CLIENT_TICK.register(VisualHud26::tick);
        ComboCounter.init();
        FakeNick.init();

        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("examplehud", "visual_hud"),
                VisualHud26::extract
        );
    }

    private static void tick(Minecraft mc) {
        while (openWeatherMenu.consumeClick()) {
            if (mc.player != null && mc.gui.screen() == null) {
                mc.gui.setScreen(new ClickGuiScreen());
            }
        }
        tickAutoSprint(mc);
        WeatherEffects.tick(mc);
        ComboCounter.tick(mc);
    }

    /** Auto Sprint: keeps the sprint key down while you hold forward. */
    private static void tickAutoSprint(Minecraft mc) {
        if (mc.player == null) return;

        boolean active = SPRINT.enabled
                && mc.gui.screen() == null
                && mc.options.keyUp.isDown()
                && !mc.options.keyShift.isDown();

        if (active) {
            mc.options.keySprint.setDown(true);
            sprintHeldByMod = true;
        } else if (sprintHeldByMod) {
            mc.options.keySprint.setDown(false);
            sprintHeldByMod = false;
        }
    }

    private static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;

        Font font = mc.font;
        int sw = g.guiWidth();
        int sh = g.guiHeight();
        float time = (System.currentTimeMillis() % 20000L) / 20000f;

        if (WATERMARK.enabled) watermark(g, font, time);
        if (ARRAYLIST.enabled) moduleList(g, font, sw, time);
        if (INFO.enabled) info(g, font, mc, sh, time);
        ComboCounter.render(g, font, sw, sh);
        HudExtras.render(g, font, mc, sw, sh);
    }

    private static void watermark(GuiGraphicsExtractor g, Font font, float time) {
        String text = "MyClient";
        int w = Ui.width(font, text) + 10;
        g.fill(4, 4, 4 + w, 16, BG);
        g.fill(4, 4, 4 + w, 5, rainbow(time, 0));
        Ui.text(g, font, text, 9, 7, 0xFFFFFFFF, true);
    }

    private static void moduleList(GuiGraphicsExtractor g, Font font, int sw, float time) {
        for (Module m : MODULES) {
            m.anim = Mth.lerp(0.15f, m.anim, m.isOn() ? 1f : 0f);
        }

        List<Module> visible = new ArrayList<>();
        for (Module m : MODULES) if (m.anim > 0.01f) visible.add(m);
        visible.sort(Comparator.comparingInt((Module m) -> Ui.width(font, m.label())).reversed());

        int y = 4;
        int i = 0;
        for (Module m : visible) {
            int w = Ui.width(font, m.label()) + 8;
            int x = sw - (int) (w * m.anim);
            int color = rainbow(time, i);

            g.fill(x - 2, y, sw, y + 11, BG);
            g.fill(sw - 1, y, sw, y + 11, color);
            Ui.text(g, font, m.label(), x + 2, y + 2, color, true);

            y += (int) (11 * m.anim);
            i++;
        }
    }

    private static void info(GuiGraphicsExtractor g, Font font, Minecraft mc, int sh, float time) {
        String xyz = String.format("XYZ  %.1f  %.1f  %.1f",
                mc.player.getX(), mc.player.getY(), mc.player.getZ());
        String fps = mc.getFps() + " FPS";

        int y = sh - 24;
        g.fill(4, y - 2, 8 + Ui.width(font, xyz) + 4, sh - 4, BG);
        Ui.text(g, font, xyz, 6, y, 0xFFFFFFFF, true);
        Ui.text(g, font, fps, 6, y + 10, rainbow(time, 3), true);
    }

    private static int rainbow(float time, int index) {
        float hue = (time + index * 0.06f) % 1f;
        return Color.HSBtoRGB(hue, 0.6f, 1f) | 0xFF000000;
    }
}
