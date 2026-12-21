package com.example.hud;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.List;
import java.util.Optional;

/**
 * Fake Nick: replaces your nickname with another one and adds a rank prefix in chat messages
 * that you receive. Purely visual, on your screen only. The server and other players
 * still see your real name.
 */
public final class FakeNick {

    public static boolean enabled = false;
    public static String nick = "Player";
    public static int server = 0;
    public static int rank = 0;

    public static final List<String> SERVER_NAMES = List.of("Generic", "FunTime", "HolyWorld", "ReallyWorld");

    private static final List<List<String>> RANKS = List.of(
            List.of("None", "VIP", "PREMIUM", "DIAMOND", "LEGEND", "CREATOR"),
            List.of("None", "БАРОН", "СТРАЖ", "ГЕРОЙ", "АСПИД", "СКВИД", "ГЛАВА", "ЭЛИТА",
                    "ТИТАН", "ПРИНЦ", "КНЯЗЬ", "ГЕРЦОГ"),
            List.of("None", "LITE", "VIP", "PREMIUM", "PALADIN", "SAPPHIRE", "JUPITER", "ETERNITY",
                    "STAR", "KING", "SPONSOR"),
            List.of("None", "HERO", "TITAN", "AVENGER", "OVERLORD", "MAGISTER", "IMPERATOR", "DRAGON",
                    "BUNNY", "RABBIT", "COBRA", "BULL", "TIGER", "HYDRA")
    );

    private static final int[] PALETTE = {
            0x55FF55, 0x55FFFF, 0x5599FF, 0xFF77FF, 0xFFAA00, 0xFF5555, 0xFFFF55, 0x00CCAA, 0xBB66FF
    };

    private FakeNick() {}

    public static void init() {
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> overlay ? message : apply(message));
    }

    public static List<String> rankOptions() {
        return RANKS.get(Math.max(0, Math.min(server, RANKS.size() - 1)));
    }

    public static void setServer(int value) {
        server = value;
        rank = 0; // ranks differ between servers
    }

    /** Name shown in this client's own menu. */
    public static String display(String real) {
        return enabled && !nick.isBlank() ? nick : real;
    }

    private static String realName() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) return mc.player.getName().getString();
        return mc.getUser().getName();
    }

    private static Component rankPrefix() {
        List<String> ranks = rankOptions();
        if (rank <= 0 || rank >= ranks.size()) return Component.empty();
        return Component.literal("[" + ranks.get(rank) + "] ")
                .withStyle(Style.EMPTY.withColor(PALETTE[(rank - 1) % PALETTE.length]));
    }

    public static Component apply(Component message) {
        if (!enabled || nick.isBlank()) return message;

        String real = realName();
        if (real == null || real.isEmpty() || !message.getString().contains(real)) return message;

        MutableComponent out = Component.empty();

        FormattedText.StyledContentConsumer<Object> consumer = (style, text) -> {
            int pos = 0;
            int i = text.indexOf(real);
            if (i < 0) {
                out.append(Component.literal(text).withStyle(style));
                return Optional.empty();
            }
            while (i >= 0) {
                out.append(Component.literal(text.substring(pos, i)).withStyle(style));
                out.append(rankPrefix());
                out.append(Component.literal(nick).withStyle(style));
                pos = i + real.length();
                i = text.indexOf(real, pos);
            }
            out.append(Component.literal(text.substring(pos)).withStyle(style));
            return Optional.empty();
        };

        message.visit(consumer, Style.EMPTY);
        return out;
    }
}
