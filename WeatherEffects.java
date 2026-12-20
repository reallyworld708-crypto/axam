package com.example.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;

import java.util.EnumMap;
import java.util.Map;

/** Client-side weather and seasons. Only you see it; the server and other players are unaffected. */
public final class WeatherEffects {

    public enum Mode {
        CLEAR("Clear"), RAIN("Rain"), THUNDER("Thunder"), HAIL("Hail"),
        WINTER("Winter"), SUMMER("Summer"), AUTUMN("Autumn"), SPRING("Spring");

        public final String label;

        Mode(String label) {
            this.label = label;
        }

        /** Modes that have a vanilla sound to play. */
        public boolean hasSound() {
            return this == RAIN || this == THUNDER || this == HAIL || this == SPRING;
        }

        public boolean hasStrength() {
            return this != CLEAR && this != SUMMER;
        }
    }

    /** Settings of one weather mode. */
    public static final class Setting {
        public boolean on = false;
        public float strength = 1f; // 0..1
        public float volume = 1f;   // 0..1
    }

    private static final Map<Mode, Setting> SETTINGS = new EnumMap<>(Mode.class);

    static {
        for (Mode m : Mode.values()) SETTINGS.put(m, new Setting());
    }

    private static final RandomSource RNG = RandomSource.create();
    private static int soundTimer = 0;

    private static final ParticleOptions[] LEAVES = {
            new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.ORANGE_CONCRETE_POWDER.defaultBlockState()),
            new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.YELLOW_CONCRETE_POWDER.defaultBlockState()),
            new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.RED_TERRACOTTA.defaultBlockState())
    };

    private WeatherEffects() {}

    public static Setting get(Mode mode) {
        return SETTINGS.get(mode);
    }

    public static boolean anyOn() {
        for (Setting s : SETTINGS.values()) if (s.on) return true;
        return false;
    }

    public static void allOff() {
        for (Setting s : SETTINGS.values()) s.on = false;
    }

    /** Text for the HUD module list. */
    public static String label() {
        StringBuilder sb = new StringBuilder();
        int count = 0;
        Mode only = null;
        for (Mode m : Mode.values()) {
            if (!get(m).on) continue;
            if (count > 0) sb.append(", ");
            sb.append(m.label);
            only = m;
            count++;
        }
        if (count == 1 && only.hasStrength()) {
            return only.label + " " + Math.round(get(only).strength * 100) + "%";
        }
        return sb.toString();
    }

    public static void tick(Minecraft mc) {
        if (!anyOn() || mc.level == null || mc.player == null) return;

        ClientLevel level = mc.level;
        float rain = 0f;
        float thunder = 0f;

        for (Mode m : Mode.values()) {
            Setting s = get(m);
            if (!s.on) continue;
            switch (m) {
                case RAIN -> rain = Math.max(rain, s.strength);
                case THUNDER -> { rain = Math.max(rain, s.strength); thunder = Math.max(thunder, s.strength); }
                case HAIL -> rain = Math.max(rain, 0.6f * s.strength);
                case SPRING -> rain = Math.max(rain, 0.25f * s.strength);
                default -> { }
            }
        }

        // Clear wins over any precipitation
        if (get(Mode.CLEAR).on) {
            rain = 0f;
            thunder = 0f;
        }

        level.setRainLevel(rain);
        level.setThunderLevel(thunder);

        if (mc.isPaused()) return;

        spawnParticles(mc);
        playSounds(mc);
    }

    private static void spawnParticles(Minecraft mc) {
        for (Mode m : Mode.values()) {
            Setting s = get(m);
            if (!s.on) continue;
            int n = Math.round(14 * s.strength);
            if (n <= 0) continue;

            switch (m) {
                case WINTER -> spawn(mc, ParticleTypes.SNOWFLAKE, n * 2, -0.06, 0.02);
                case HAIL -> spawn(mc, ParticleTypes.ITEM_SNOWBALL, n, -0.9, 0.05);
                case SPRING -> spawn(mc, ParticleTypes.CHERRY_LEAVES, Math.max(1, n / 2), -0.04, 0.03);
                case AUTUMN -> {
                    for (ParticleOptions leaf : LEAVES) spawn(mc, leaf, Math.max(1, n / 4), -0.03, 0.04);
                }
                default -> { }
            }
        }
    }

    private static void spawn(Minecraft mc, ParticleOptions particle, int count, double vy, double drift) {
        ClientLevel level = mc.level;
        double px = mc.player.getX();
        double py = mc.player.getY();
        double pz = mc.player.getZ();

        for (int i = 0; i < count; i++) {
            double x = px + (RNG.nextDouble() - 0.5) * 32;
            double y = py + 5 + RNG.nextDouble() * 8;
            double z = pz + (RNG.nextDouble() - 0.5) * 32;

            if (!level.canSeeSky(BlockPos.containing(x, y, z))) continue; // not indoors

            level.addParticle(particle, x, y, z,
                    (RNG.nextDouble() - 0.5) * drift, vy, (RNG.nextDouble() - 0.5) * drift);
        }
    }

    private static void playSounds(Minecraft mc) {
        soundTimer++;

        for (Mode m : Mode.values()) {
            Setting s = get(m);
            if (!s.on || !m.hasSound() || s.volume <= 0f) continue;

            switch (m) {
                case RAIN, SPRING -> {
                    if (soundTimer % 25 == 0) {
                        float v = s.volume * (m == Mode.SPRING ? 0.5f : 1f);
                        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WEATHER_RAIN, 1.0f, v));
                    }
                }
                case HAIL -> {
                    if (soundTimer % 12 == 0) {
                        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WEATHER_RAIN, 1.6f, s.volume));
                    }
                }
                case THUNDER -> {
                    if (soundTimer % 25 == 0) {
                        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WEATHER_RAIN, 1.0f, s.volume));
                    }
                    if (RNG.nextInt(400) == 0) {
                        mc.getSoundManager().play(
                                SimpleSoundInstance.forUI(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.0f, s.volume));
                    }
                }
                default -> { }
            }
        }
    }
}
