package com.example.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

/**
 * macOS-style window: title bar with search, module cards with toggles and sliders,
 * animated blue background, category dock at the bottom.
 *
 * Click the card header or the switch: on/off. Drag sliders, or scroll the wheel over a
 * slider for exact 1% steps. Wheel elsewhere scrolls. The red dot or Esc closes.
 */
public class ClickGuiScreen extends Screen {

    private static final int BLUE = 0xFF3B6CFF;
    private static final int OFF = 0xFF2A3042;
    private static final int CARD = 0xC0141A2C;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int TEXT_DIM = 0xFF8D96AD;
    private static final int TEXT_MID = 0xFFE6EAF5;

    private enum Kind { SLIDER, MODE, TEXT }

    private static final class Setting {
        final String name;
        final Kind kind;
        // slider (0..1)
        DoubleSupplier get;
        DoubleConsumer set;
        // mode
        Supplier<List<String>> options;
        IntSupplier index;
        IntConsumer setIndex;
        // text
        Supplier<String> text;
        Consumer<String> setText;
        EditBox box;

        private Setting(String name, Kind kind) {
            this.name = name;
            this.kind = kind;
        }

        static Setting slider(String name, DoubleSupplier get, DoubleConsumer set) {
            Setting s = Setting.slider(name, Kind.SLIDER);
            s.get = get;
            s.set = set;
            return s;
        }

        static Setting mode(String name, Supplier<List<String>> options, IntSupplier index, IntConsumer setIndex) {
            Setting s = Setting.slider(name, Kind.MODE);
            s.options = options;
            s.index = index;
            s.setIndex = setIndex;
            return s;
        }

        static Setting text(String name, Supplier<String> text, Consumer<String> setText) {
            Setting s = Setting.slider(name, Kind.TEXT);
            s.text = text;
            s.setText = setText;
            return s;
        }
    }

    private static final class Entry {
        final String name;
        final String desc;
        final BooleanSupplier on;
        final Runnable toggle;
        final List<Setting> settings = new ArrayList<>();
        float anim;

        Entry(String name, String desc, BooleanSupplier on, Runnable toggle) {
            this.name = name;
            this.desc = desc;
            this.on = on;
            this.toggle = toggle;
            this.anim = on.getAsBoolean() ? 1f : 0f;
        }
    }

    private static final class Category {
        final String name;
        final String subtitle;
        final List<Entry> entries = new ArrayList<>();

        Category(String name, String subtitle) {
            this.name = name;
            this.subtitle = subtitle;
        }
    }

    private static final class Card {
        Entry e;
        List<String> descLines;
        int x, y, w, h, headerH;
    }

    private final List<Category> categories = new ArrayList<>();
    private int tab = 0;
    private float scroll = 0f;
    private int contentH = 0;

    private EditBox search;

    private Setting dragging;
    private int dragX0;
    private int dragW;

    // layout
    private int pw, ph, x0, y0;

    public ClickGuiScreen() {
        super(Component.literal("Menu"));
        build();
    }

    private void build() {
        Category combat = new Category("Combat", "Display-only helpers: they show info, they do not act for you.");
        combat.entries.add(new Entry("Combo counter",
                "Shows your hit streak under the crosshair.",
                () -> VisualHud26.COMBO.enabled,
                () -> VisualHud26.COMBO.enabled = !VisualHud26.COMBO.enabled));
        combat.entries.add(new Entry("Target HUD",
                "Name and health of the player or mob you are looking at. Display only.",
                () -> VisualHud26.TARGET.enabled,
                () -> VisualHud26.TARGET.enabled = !VisualHud26.TARGET.enabled));

        Category movement = new Category("Movement", "Comfort while moving.");
        movement.entries.add(new Entry("Auto Sprint",
                "Holds the sprint key while you walk forward.",
                () -> VisualHud26.SPRINT.enabled,
                () -> VisualHud26.SPRINT.enabled = !VisualHud26.SPRINT.enabled));

        Category visuals = new Category("Visuals", "Weather, seasons and fake nick. Only you see them.");
        String[] descs = {
                "Clear sky. Cancels rain and thunder on your screen.",
                "Rain on your screen.",
                "Thunderstorm with dark sky and thunder sounds.",
                "Fast icy particles falling with light rain.",
                "Falling snow around you.",
                "Clear, sunny sky without precipitation.",
                "Orange and yellow leaves falling around you.",
                "Light rain and falling petals."
        };
        WeatherEffects.Mode[] modes = WeatherEffects.Mode.values();
        for (int i = 0; i < modes.length; i++) {
            WeatherEffects.Mode m = modes[i];
            WeatherEffects.Setting s = WeatherEffects.get(m);
            Entry e = new Entry(m.label, descs[i], () -> s.on, () -> s.on = !s.on);
            if (m.hasStrength()) e.settings.add(Setting.slider("Strength", () -> s.strength, v -> s.strength = (float) v));
            if (m.hasSound()) e.settings.add(Setting.slider("Sound", () -> s.volume, v -> s.volume = (float) v));
            visuals.entries.add(e);
        }

        Entry nick = new Entry("Fake Nick",
                "Replaces your nickname and adds a rank prefix in chat. Only you see it.",
                () -> FakeNick.enabled,
                () -> FakeNick.enabled = !FakeNick.enabled);
        nick.settings.add(Setting.text("Nick", () -> FakeNick.nick, v -> FakeNick.nick = v));
        nick.settings.add(Setting.mode("Server", () -> FakeNick.SERVER_NAMES, () -> FakeNick.server, FakeNick::setServer));
        nick.settings.add(Setting.mode("Rank", FakeNick::rankOptions, () -> FakeNick.rank, v -> FakeNick.rank = v));
        visuals.entries.add(nick);

        Category iface = new Category("Interface", "Parts of the HUD on your screen.");
        iface.entries.add(new Entry("Watermark",
                "Client name in the top left corner.",
                () -> VisualHud26.WATERMARK.enabled,
                () -> VisualHud26.WATERMARK.enabled = !VisualHud26.WATERMARK.enabled));
        iface.entries.add(new Entry("Module list",
                "Animated list of enabled modules on the right.",
                () -> VisualHud26.ARRAYLIST.enabled,
                () -> VisualHud26.ARRAYLIST.enabled = !VisualHud26.ARRAYLIST.enabled));
        iface.entries.add(new Entry("Coordinates and FPS",
                "Your XYZ position and FPS in the bottom left.",
                () -> VisualHud26.INFO.enabled,
                () -> VisualHud26.INFO.enabled = !VisualHud26.INFO.enabled));
        iface.entries.add(new Entry("Keystrokes",
                "Shows the movement keys and space you are pressing.",
                () -> VisualHud26.KEYSTROKES.enabled,
                () -> VisualHud26.KEYSTROKES.enabled = !VisualHud26.KEYSTROKES.enabled));
        iface.entries.add(new Entry("Potion effects",
                "List of your active effects with the time left.",
                () -> VisualHud26.EFFECTS.enabled,
                () -> VisualHud26.EFFECTS.enabled = !VisualHud26.EFFECTS.enabled));
        iface.entries.add(new Entry("Clock",
                "Current time at the top of the screen.",
                () -> VisualHud26.CLOCK.enabled,
                () -> VisualHud26.CLOCK.enabled = !VisualHud26.CLOCK.enabled));

        categories.add(combat);
        categories.add(movement);
        categories.add(visuals);
        categories.add(iface);
    }

    @Override
    protected void init() {
        layout();
        search = new EditBox(this.font, x0 + pw / 2 - 58, y0 + 8, 116, 10, Component.literal("Search"));
        search.setBordered(false);
        search.setHint(Component.literal("Search modules..."));
        search.setTextColor(WHITE);
        this.addWidget(search);

        for (Category c : categories) {
            for (Entry e : c.entries) {
                for (Setting st : e.settings) {
                    if (st.kind != Kind.TEXT) continue;
                    EditBox b = new EditBox(this.font, -1000, -1000, 80, 10, Component.literal(st.name));
                    b.setBordered(false);
                    b.setMaxLength(16);
                    b.setValue(st.text.get());
                    b.setTextColor(WHITE);
                    b.setResponder(st.setText);
                    this.addWidget(b);
                    st.box = b;
                }
            }
        }
    }

    // ---------- layout ----------

    private void layout() {
        pw = Math.min(480, this.width - 12);
        ph = Math.min(270, this.height - 12);
        x0 = (this.width - pw) / 2;
        y0 = (this.height - ph) / 2;
    }

    private int cardsTop() { return y0 + 58; }
    private int viewBottom() { return y0 + ph - 8; }

    private String query() {
        return search == null ? "" : search.getValue().trim().toLowerCase();
    }

    private List<Entry> visibleEntries() {
        String q = query();
        if (q.isEmpty()) return categories.get(tab).entries;
        List<Entry> all = new ArrayList<>();
        for (Category c : categories) {
            for (Entry e : c.entries) if (e.name.toLowerCase().contains(q)) all.add(e);
        }
        return all;
    }

    private List<String> wrap(String text, int maxW) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String w : text.split(" ")) {
            String t = line.length() == 0 ? w : line + " " + w;
            if (Ui.width(this.font, t) > maxW && line.length() > 0) {
                out.add(line.toString());
                line = new StringBuilder(w);
            } else {
                line = new StringBuilder(t);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    /** Masonry layout of module cards. */
    private List<Card> cards() {
        int cols = pw >= 560 ? 3 : 2;
        int gap = 8;
        int cw = pw - 20;
        int colW = (cw - gap * (cols - 1)) / cols;
        int[] colY = new int[cols];

        List<Card> list = new ArrayList<>();
        for (Entry e : visibleEntries()) {
            Card c = new Card();
            c.e = e;
            c.w = colW;
            c.descLines = wrap(e.desc, colW - 16 - 30);
            c.headerH = 9 + 10 + c.descLines.size() * 10 + 5;
            c.h = c.headerH + e.settings.size() * 22 + 3;

            int col = 0;
            for (int i = 1; i < cols; i++) if (colY[i] < colY[col]) col = i;
            c.x = x0 + 10 + col * (colW + gap);
            c.y = colY[col];
            colY[col] += c.h + gap;
            list.add(c);
        }

        int max = 0;
        for (int v : colY) max = Math.max(max, v);
        contentH = max + 30; // room for the dock
        return list;
    }

    private int maxScroll() {
        return Math.max(0, contentH - (viewBottom() - cardsTop()));
    }

    // slider geometry inside a card
    private static int trackX(Card c) { return c.x + 64; }
    private static int trackW(Card c) { return c.w - 64 - 40; }

    // dock
    private int dockW() { return categories.size() * 26 + 8; }
    private int dockX() { return x0 + pw / 2 - dockW() / 2; }
    private int dockY() { return y0 + ph - 30; }

    // ---------- render ----------

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        layout();
        Font font = this.font;
        float time = (System.currentTimeMillis() % 200000L) / 1000f;

        g.fill(0, 0, this.width, this.height, 0x66000000);

        // window
        rrect(g, x0 - 1, y0 - 1, x0 + pw + 1, y0 + ph + 1, 11, 0xFF1E2333);
        gradientRect(g, x0, y0, x0 + pw, y0 + ph, 10, 0xFF090C18, 0xFF0A1944);

        // slow blue smoke
        g.enableScissor(x0 + 8, y0 + 22, x0 + pw - 8, y0 + ph - 8);
        blob(g, x0 + pw * 0.25f + (float) Math.sin(time * 0.31) * 50, y0 + ph * 0.62f + (float) Math.cos(time * 0.27) * 25, 75, 0x242F66FF);
        blob(g, x0 + pw * 0.70f + (float) Math.cos(time * 0.23) * 55, y0 + ph * 0.50f + (float) Math.sin(time * 0.35) * 30, 85, 0x203B6CFF);
        blob(g, x0 + pw * 0.50f + (float) Math.sin(time * 0.19) * 70, y0 + ph * 0.85f + (float) Math.cos(time * 0.30) * 20, 70, 0x1E1F4FE0);
        blob(g, x0 + pw * 0.15f + (float) Math.cos(time * 0.21) * 30, y0 + ph * 0.30f, 55, 0x30000008);
        blob(g, x0 + pw * 0.85f + (float) Math.sin(time * 0.26) * 25, y0 + ph * 0.25f, 60, 0x30000008);
        g.disableScissor();

        drawTitleBar(g, font, mx, my, delta);
        drawHeader(g, font);
        drawCards(g, font, mx, my);
        drawDock(g, font, mx, my);

        search.extractRenderState(g, mx, my, delta);
    }

    private void drawTitleBar(GuiGraphicsExtractor g, Font font, int mx, int my, float delta) {
        // bar background (top corners rounded)
        rrect(g, x0, y0, x0 + pw, y0 + 24, 10, 0xFF0B0D16);
        g.fill(x0, y0 + 14, x0 + pw, y0 + 22, 0xFF0B0D16);
        g.fill(x0, y0 + 22, x0 + pw, y0 + 23, 0xFF151927);

        // traffic lights
        rrect(g, x0 + 9, y0 + 8, x0 + 15, y0 + 14, 3, 0xFFFF5F57);
        rrect(g, x0 + 21, y0 + 8, x0 + 27, y0 + 14, 3, 0xFFFEBC2E);
        rrect(g, x0 + 33, y0 + 8, x0 + 39, y0 + 14, 3, 0xFF28C840);

        // search icon, back and forward
        bits(g, x0 + 49, y0 + 7, new int[]{0b01110, 0b10001, 0b10001, 0b10001, 0b01111, 0b00001}, 5, 0xFFB5BDD3);
        g.fill(x0 + 53, y0 + 12, x0 + 55, y0 + 14, 0xFFB5BDD3);
        bits(g, x0 + 66, y0 + 7, new int[]{0b001, 0b010, 0b100, 0b010, 0b001}, 3, 0xFFB5BDD3);
        bits(g, x0 + 76, y0 + 7, new int[]{0b100, 0b010, 0b001, 0b010, 0b100}, 3, 0xFFB5BDD3);

        // center search pill
        rrect(g, x0 + pw / 2 - 70, y0 + 4, x0 + pw / 2 + 70, y0 + 19, 6, 0xFF151927);

        // user
        String name = this.minecraft != null && this.minecraft.player != null
                ? this.minecraft.player.getName().getString() : "Player";
        name = FakeNick.display(name);
        int nw = Ui.width(font, name);
        int ux = x0 + pw - 12 - nw;
        Ui.text(g, font, name, ux, y0 + 8, TEXT_MID, false);
        rrect(g, ux - 14, y0 + 6, ux - 4, y0 + 16, 3, BLUE);
        String letter = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
        Ui.text(g, font, letter, ux - 9 - Ui.width(font, letter) / 2 + 1, y0 + 8, WHITE, false);
    }

    private void drawHeader(GuiGraphicsExtractor g, Font font) {
        String q = query();
        String title = q.isEmpty() ? categories.get(tab).name : "Search";
        String sub = q.isEmpty() ? categories.get(tab).subtitle : "Results for \"" + search.getValue().trim() + "\"";
        Ui.text(g, font, title, x0 + 12, y0 + 32, WHITE, true);
        Ui.text(g, font, sub, x0 + 12, y0 + 44, TEXT_DIM, false);
    }

    private void drawCards(GuiGraphicsExtractor g, Font font, int mx, int my) {
        List<Card> list = cards();
        scroll = Mth.clamp(scroll, 0, maxScroll());

        for (Category cat : categories) {
            for (Entry en : cat.entries) {
                for (Setting st : en.settings) {
                    if (st.box != null) st.box.setX(-1000);
                }
            }
        }

        g.enableScissor(x0 + 4, cardsTop(), x0 + pw - 4, viewBottom());
        for (Card c : list) {
            int top = cardsTop() + c.y - (int) scroll;
            if (top + c.h < cardsTop() || top > viewBottom()) continue;
            Entry e = c.e;

            boolean on = e.on.getAsBoolean();
            e.anim = Mth.lerp(0.25f, e.anim, on ? 1f : 0f);

            rrect(g, c.x - 1, top - 1, c.x + c.w + 1, top + c.h + 1, 8, 0x20FFFFFF);
            rrect(g, c.x, top, c.x + c.w, top + c.h, 7, CARD);

            Ui.text(g, font, e.name, c.x + 8, top + 7, WHITE, true);
            for (int i = 0; i < c.descLines.size(); i++) {
                Ui.text(g, font, c.descLines.get(i), c.x + 8, top + 19 + i * 10, TEXT_DIM, false);
            }

            // switch
            int tx = c.x + c.w - 8 - 22;
            rrect(g, tx, top + 7, tx + 22, top + 18, 5, mix(OFF, BLUE, e.anim));
            int kx = tx + 2 + Math.round(e.anim * 11f);
            rrect(g, kx, top + 9, kx + 7, top + 16, 3, 0xFFEAF0FF);

            // settings
            for (int i = 0; i < e.settings.size(); i++) {
                Setting st = e.settings.get(i);
                int sy = top + c.headerH + i * 22;

                g.fill(c.x + 8, sy - 3, c.x + c.w - 8, sy - 2, 0x18FFFFFF);
                Ui.text(g, font, st.name, c.x + 8, sy + 5, TEXT_MID, true);

                switch (st.kind) {
                    case SLIDER -> {
                        double v = Mth.clamp(st.get.getAsDouble(), 0, 1);
                        int tx0 = trackX(c);
                        int tw = trackW(c);
                        rrect(g, tx0, sy + 7, tx0 + tw, sy + 11, 2, 0xFF252B3D);
                        int fillW = Math.max(4, (int) (tw * v));
                        rrect(g, tx0, sy + 7, tx0 + fillW, sy + 11, 2, BLUE);
                        int kx2 = tx0 + (int) (tw * v) - 3;
                        rrect(g, kx2, sy + 5, kx2 + 7, sy + 13, 3, 0xFFEAF0FF);

                        String val = Math.round(v * 100) + "%";
                        Ui.text(g, font, val, c.x + c.w - 8 - Ui.width(font, val), sy + 5, 0xFFAAB3C8, false);
                    }
                    case MODE -> {
                        rrect(g, trackX(c), sy + 2, c.x + c.w - 8, sy + 16, 5, 0xFF1A2033);
                        Ui.text(g, font, st.options.get().get(Math.max(0, Math.min(st.index.getAsInt(), st.options.get().size() - 1))), trackX(c) + 7, sy + 5, TEXT_MID, false);
                        bits(g, c.x + c.w - 8 - 12, sy + 8, new int[]{0b10001, 0b01010, 0b00100}, 5, TEXT_DIM);
                    }
                    case TEXT -> {
                        rrect(g, trackX(c), sy + 2, c.x + c.w - 8, sy + 16, 5, 0xFF1A2033);
                        if (st.box != null) {
                            st.box.setX(trackX(c) + 7);
                            st.box.setY(sy + 4);
                            st.box.setWidth(c.w - 72 - 14);
                            st.box.extractRenderState(g, mx, my, 0f);
                        }
                    }
                }
            }
        }
        g.disableScissor();

        if (list.isEmpty()) {
            Ui.text(g, font, "Nothing found", x0 + 12, cardsTop() + 6, TEXT_DIM, false);
        }
    }

    private void drawDock(GuiGraphicsExtractor g, Font font, int mx, int my) {
        rrect(g, dockX() - 1, dockY() - 1, dockX() + dockW() + 1, dockY() + 23, 9, 0x30FFFFFF);
        rrect(g, dockX(), dockY(), dockX() + dockW(), dockY() + 22, 8, 0xE0121726);

        for (int i = 0; i < categories.size(); i++) {
            int bx = dockX() + 4 + i * 26;
            boolean sel = i == tab && query().isEmpty();
            boolean hover = mx >= bx && mx < bx + 22 && my >= dockY() + 2 && my < dockY() + 20;

            if (sel) rrect(g, bx, dockY() + 2, bx + 22, dockY() + 20, 6, 0xFF2A3350);
            else if (hover) rrect(g, bx, dockY() + 2, bx + 22, dockY() + 20, 6, 0xFF1B2136);

            iconCentered(g, categories.get(i).name, bx + 11, dockY() + 11, sel ? WHITE : 0xFF7E88A3);
        }
    }

    // ---------- input ----------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        layout();
        double mx = event.x();
        double my = event.y();
        int button = event.button();

        // red dot closes
        if (button == 0 && mx >= x0 + 8 && mx < x0 + 16 && my >= y0 + 7 && my < y0 + 15) {
            this.onClose();
            return true;
        }

        // back / forward
        if (button == 0 && my >= y0 + 5 && my < y0 + 16) {
            if (mx >= x0 + 62 && mx < x0 + 72) { switchTab(tab - 1); return true; }
            if (mx >= x0 + 72 && mx < x0 + 84) { switchTab(tab + 1); return true; }
        }

        if (search.isMouseOver(mx, my)) {
            return super.mouseClicked(event, doubleClick);
        }
        search.setFocused(false);
        for (Category cat : categories) {
            for (Entry en : cat.entries) {
                for (Setting st : en.settings) {
                    if (st.box != null) st.box.setFocused(false);
                }
            }
        }

        // dock
        for (int i = 0; i < categories.size(); i++) {
            int bx = dockX() + 4 + i * 26;
            if (mx >= bx && mx < bx + 22 && my >= dockY() + 2 && my < dockY() + 20) {
                search.setValue("");
                switchTab(i);
                return true;
            }
        }

        // cards
        if ((button == 0 || button == 1) && my >= cardsTop() && my < viewBottom()) {
            for (Card c : cards()) {
                int top = cardsTop() + c.y - (int) scroll;
                if (mx < c.x || mx >= c.x + c.w || my < top || my >= top + c.h) continue;

                if (my < top + c.headerH) {
                    if (button == 0) c.e.toggle.run();
                    return true;
                }

                for (int i = 0; i < c.e.settings.size(); i++) {
                    Setting st = c.e.settings.get(i);
                    int sy = top + c.headerH + i * 22;
                    if (my < sy || my >= sy + 18) continue;

                    if (button == 0 && st.kind == Kind.SLIDER && mx >= trackX(c) - 4 && mx < trackX(c) + trackW(c) + 4) {
                        dragging = st;
                        dragX0 = trackX(c);
                        dragW = trackW(c);
                        applyDrag(mx);
                        return true;
                    }
                    if (st.kind == Kind.MODE && mx >= trackX(c)) {
                        int n = st.options.get().size();
                        int delta = button == 1 ? -1 : 1;
                        st.setIndex.accept(((st.index.getAsInt() + delta) % n + n) % n);
                        return true;
                    }
                    if (button == 0 && st.kind == Kind.TEXT && mx >= trackX(c)) {
                        return super.mouseClicked(event, doubleClick);
                    }
                }
                return true;
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    private void switchTab(int index) {
        int n = categories.size();
        tab = ((index % n) + n) % n;
        scroll = 0f;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging != null) {
            applyDrag(event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = null;
        return super.mouseReleased(event);
    }

    private void applyDrag(double mx) {
        double v = Mth.clamp((mx - dragX0) / dragW, 0, 1);
        dragging.set.accept(Math.round(v * 100) / 100.0);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        layout();

        // over a slider: exact 1% steps
        if (my >= cardsTop() && my < viewBottom()) {
            for (Card c : cards()) {
                int top = cardsTop() + c.y - (int) scroll;
                for (int i = 0; i < c.e.settings.size(); i++) {
                    int sy = top + c.headerH + i * 22;
                    if (mx >= c.x && mx < c.x + c.w && my >= sy && my < sy + 18) {
                        Setting s = c.e.settings.get(i);
                        if (s.kind != Kind.SLIDER) continue;
                        int cur = (int) Math.round(s.get.getAsDouble() * 100);
                        cur = Mth.clamp(cur + (scrollY > 0 ? 1 : -1), 0, 100);
                        s.set.accept(cur / 100.0);
                        return true;
                    }
                }
            }
        }

        scroll = Mth.clamp(scroll - (float) scrollY * 16f, 0, maxScroll());
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---------- drawing helpers ----------

    private static void blob(GuiGraphicsExtractor g, float cx, float cy, int r, int color) {
        rrect(g, (int) (cx - r), (int) (cy - r), (int) (cx + r), (int) (cy + r), r, color);
    }

    private static void gradientRect(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int r, int top, int bottom) {
        int h = y1 - y0;
        for (int i = 0; i < h; i++) {
            int inset = 0;
            if (i < r) {
                double dy = r - i - 0.5;
                inset = (int) Math.round(r - Math.sqrt(Math.max(0, r * r - dy * dy)));
            } else if (i >= h - r) {
                double dy = i - (h - r) + 0.5;
                inset = (int) Math.round(r - Math.sqrt(Math.max(0, r * r - dy * dy)));
            }
            g.fill(x0 + inset, y0 + i, x1 - inset, y0 + i + 1, mix(top, bottom, i / (float) h));
        }
    }

    private static void rrect(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int r, int color) {
        r = Math.max(0, Math.min(r, Math.min(x1 - x0, y1 - y0) / 2));
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = (int) Math.round(r - Math.sqrt(Math.max(0, r * r - dy * dy)));
            g.fill(x0 + inset, y0 + i, x1 - inset, y0 + i + 1, color);
            g.fill(x0 + inset, y1 - i - 1, x1 - inset, y1 - i, color);
        }
        g.fill(x0, y0 + r, x1, y1 - r, color);
    }

    private static void bits(GuiGraphicsExtractor g, int x, int y, int[] rows, int w, int color) {
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < w; c++) {
                if ((rows[r] & (1 << (w - 1 - c))) != 0) g.fill(x + c, y + r, x + c + 1, y + r + 1, color);
            }
        }
    }

    private static void iconCentered(GuiGraphicsExtractor g, String name, int cx, int cy, int color) {
        int[] rows;
        int w;
        switch (name) {
            case "Combat" -> {
                rows = new int[]{0b1000001, 0b0100010, 0b0010100, 0b0001000, 0b0010100, 0b0100010, 0b1000001};
                w = 7;
            }
            case "Movement" -> {
                rows = new int[]{0b0001000, 0b0000100, 0b1111110, 0b0000100, 0b0001000};
                w = 7;
            }
            case "Visuals" -> {
                rows = new int[]{0b000111000, 0b011000110, 0b100010001, 0b011000110, 0b000111000};
                w = 9;
            }
            default -> {
                rows = new int[]{0b1111111, 0b1000001, 0b1111111, 0b1000001, 0b1000001, 0b1111111};
                w = 7;
            }
        }
        bits(g, cx - w / 2, cy - rows.length / 2, rows, w, color);
    }

    private static int mix(int a, int b, float t) {
        int al = Math.round(Mth.lerp(t, (a >>> 24) & 255, (b >>> 24) & 255));
        int r = Math.round(Mth.lerp(t, (a >> 16) & 255, (b >> 16) & 255));
        int gr = Math.round(Mth.lerp(t, (a >> 8) & 255, (b >> 8) & 255));
        int bl = Math.round(Mth.lerp(t, a & 255, b & 255));
        return (al << 24) | (r << 16) | (gr << 8) | bl;
    }
}
