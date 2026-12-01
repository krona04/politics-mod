package net.krona.politicsmod.client.dashboard;

import net.krona.politicsmod.client.CountryDashboardScreen;
import net.krona.politicsmod.client.IdeologyTestScreen;
import net.krona.politicsmod.client.ui.FlatButton;
import net.krona.politicsmod.client.ui.UiKit;
import net.krona.politicsmod.ideology.Axis;
import net.krona.politicsmod.ideology.IdeologyView;
import net.krona.politicsmod.network.CountryDetailsPayload;
import net.krona.politicsmod.realm.Breakdown;
import net.krona.politicsmod.statecraft.Line;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The compass with the countries and citizens on it, the country's position and ideology, how popular each ideology
 * is, and the viewer's own views.
 */
class IdeologyPage extends DashboardTab {

    private static final int ROW = 11;
    /** Compass axis pairs: horizontal, vertical. */
    private static final Axis[][] PAIRS = {{Axis.ECONOMY, Axis.STATE}, {Axis.DIPLOMACY, Axis.SOCIETY}};

    private static int pair = 0;

    private int mapX, mapY, size, rx, rw, listTop, listRows;
    private int scroll = 0;
    private String selected = "";
    private FlatButton btnPair, btnTest, btnChoose, btnProclaim;

    IdeologyPage(CountryDashboardScreen screen) {
        super(screen);
    }

    @Override
    public Component title() {
        return Component.translatable("gui.politicsmod.politics.page.ideologies");
    }

    @Override
    protected void addWidgets() {
        size = Math.min(h - 16, w * 42 / 100);
        mapX = x;
        mapY = y + 15;
        rx = x + size + 6;
        rw = w - size - 6;

        btnPair = add(new FlatButton(x, y, size, 13, Component.empty(), () -> {
            pair = (pair + 1) % PAIRS.length;
            update();
        }).tooltip(Component.translatable("gui.politicsmod.ideology.switch_axes")));

        int by = y + h - 15;
        int bw = (rw - 4) / 3;
        btnTest = add(new FlatButton(rx, by, bw, 15, Component.translatable("gui.politicsmod.ideology.test"),
                () -> minecraft().setScreen(new IdeologyTestScreen(screen))));
        btnChoose = add(new FlatButton(rx + bw + 2, by, bw, 15, Component.translatable("gui.politicsmod.ideology.choose"), () -> {
            if (!selected.isEmpty()) screen.runCommand("politicsmod ideology choose " + selected);
        }));
        btnProclaim = add(new FlatButton(rx + 2 * bw + 4, by, rw - 2 * bw - 4, 15, Component.empty(), FlatButton.Style.PRIMARY, () -> {
            CountryDetailsPayload d = details();
            if (d == null || selected.isEmpty()) return;
            boolean official = selected.equals(d.ideology().official());
            screen.runCommand("politicsmod ideology proclaim " + (official ? "politicsmod:none" : selected));
        }));

        // Right column: country card (title, agreement, four axes), the list, your views, buttons
        listTop = y + 78;
        listRows = Math.max(1, (by - 13 - listTop) / ROW);
    }

    private static net.minecraft.client.Minecraft minecraft() {
        return net.minecraft.client.Minecraft.getInstance();
    }

    /** Ideologies by popularity, then in their own order (dynamic mode: only those someone holds). */
    private List<IdeologyView.Entry> entries(IdeologyView v) {
        List<IdeologyView.Entry> list = new ArrayList<>(v.choices());
        // A zone picked on the compass shows in the list even when nobody holds it yet
        IdeologyView.Entry picked = v.entry(selected);
        if (picked != null && !list.contains(picked)) list.add(picked);
        list.sort(Comparator.comparingInt((IdeologyView.Entry e) -> -(e.players() + e.villagers())));
        return list;
    }

    @Override
    public void update() {
        if (btnPair == null) return;
        btnPair.setMessage(Component.translatable(PAIRS[pair][0].nameKey()).append(" × ")
                .append(Component.translatable(PAIRS[pair][1].nameKey())));
        CountryDetailsPayload d = details();
        IdeologyView v = d == null ? null : d.ideology();
        if (v != null && selected.isEmpty()) selected = v.ideology();
        IdeologyView.Entry entry = v == null ? null : v.entry(selected);
        btnTest.active = v != null && v.testMinutes() == 0;
        btnChoose.active = btnTest.active && entry != null && !selected.equals(v.myIdeology());
        btnProclaim.visible = v != null && v.leader();
        if (v != null) {
            boolean official = !selected.isEmpty() && selected.equals(v.official());
            btnProclaim.setMessage(Component.translatable(official
                    ? "gui.politicsmod.ideology.abandon" : "gui.politicsmod.ideology.proclaim"));
            btnProclaim.active = entry != null && v.proclaimMinutes() == 0 && (official || entry.open());
        }
    }

    // ── Drawing ──────────────────────────────────────────────────────────

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        CountryDetailsPayload d = details();
        if (d == null) {
            loading(g);
            return;
        }
        IdeologyView v = d.ideology();
        renderCompass(g, mx, my, v);
        renderCountry(g, v);
        renderList(g, mx, my, v);
        renderMine(g, v);
        buttonHints(v);
    }

    private int px(int value) {
        return mapX + 3 + (value - Axis.MIN) * (size - 7) / (Axis.MAX - Axis.MIN);
    }

    private int py(int value) {
        return mapY + 3 + (Axis.MAX - value) * (size - 7) / (Axis.MAX - Axis.MIN);
    }

    private void renderCompass(GuiGraphics g, int mx, int my, IdeologyView v) {
        Axis ax = PAIRS[pair][0], ay = PAIRS[pair][1];
        int mid = size / 2;
        g.fill(mapX, mapY, mapX + size, mapY + size, UiKit.MAP_BG);
        g.fill(mapX + mid, mapY + 1, mapX + mid + 1, mapY + size - 1, 0x30FFFFFF);
        g.fill(mapX + 1, mapY + mid, mapX + size - 1, mapY + mid + 1, 0x30FFFFFF);
        g.renderOutline(mapX, mapY, size, size, UiKit.CARD_BORDER);

        // Pole names inside the edges
        Component top = Component.translatable(ay.poleKey(true)), bottom = Component.translatable(ay.poleKey(false));
        Component left = Component.translatable(ax.poleKey(false)), right = Component.translatable(ax.poleKey(true));
        g.drawString(font, UiKit.fit(font, top, size - 6), mapX + mid + 3, mapY + 3, UiKit.TEXT_MUTED, false);
        g.drawString(font, UiKit.fit(font, bottom, size - 6), mapX + mid + 3, mapY + size - 10, UiKit.TEXT_MUTED, false);
        g.drawString(font, UiKit.fit(font, left, mid - 4), mapX + 3, mapY + mid + 3, UiKit.TEXT_MUTED, false);
        int rightW = Math.min(mid - 4, font.width(right));
        g.drawString(font, UiKit.fit(font, right, mid - 4), mapX + size - 3 - rightW, mapY + mid - 10, UiKit.TEXT_MUTED, false);

        int i0 = ax.ordinal(), i1 = ay.ordinal();
        if (v.dynamic()) {
            renderZones(g, v, i0, i1);
            IdeologyView.Entry here = UiKit.inside(mx, my, mapX, mapY, size, size) ? v.zoneAt(pointAt(v, mx, my)) : null;
            if (here != null) hover(mapX, mapY, size, size, zoneLines(here));
        }
        // Ideologies: faint squares in their colour (the dynamic mode shows zones instead)
        for (IdeologyView.Entry e : v.dynamic() ? List.<IdeologyView.Entry>of() : v.ideologies()) {
            int dx = px(e.position()[i0]), dy = py(e.position()[i1]);
            boolean sel = e.id().equals(selected);
            g.fill(dx - 3, dy - 3, dx + 4, dy + 4, (sel ? 0xFF000000 : 0x80000000) | e.color());
            if (sel) g.renderOutline(dx - 4, dy - 4, 9, 9, 0xFFFFFFFF);
            hover(dx - 3, dy - 3, 7, 7, List.of(Component.translatable(e.name()).withStyle(s -> s.withColor(e.color()))));
        }
        // Citizens: dots
        for (IdeologyView.Person p : v.people()) {
            if (p.ideology().isEmpty()) continue;
            int dx = px(p.axes()[i0]), dy = py(p.axes()[i1]);
            g.fill(dx, dy, dx + 2, dy + 2, p.villager() ? 0xFF3FB8B0 : 0xFFFFFFFF);
            IdeologyView.Entry e = v.entry(p.ideology());
            MutableComponent line = Component.literal((p.villager() ? "⌂ " : "") + p.name());
            if (e != null) line.append(" — ").append(Component.translatable(e.name()));
            hover(dx - 1, dy - 1, 4, 4, List.of(line));
        }
        // Other countries, then ours on top
        String own = screen.countryName();
        for (IdeologyView.Nation n : v.nations()) {
            if (n.country().equals(own)) continue;
            int dx = px(n.axes()[i0]), dy = py(n.axes()[i1]);
            IdeologyView.Entry e = v.entry(n.ideology());
            g.renderOutline(dx - 3, dy - 3, 7, 7, 0xFF000000 | (e == null ? 0xAAAAAA : e.color()));
            MutableComponent line = Component.literal("⚑ " + n.country());
            if (e != null) line.append(" — ").append(Component.translatable(e.name()));
            hover(dx - 3, dy - 3, 7, 7, List.of(line));
        }
        int cx = px(v.countryAxes()[i0]), cy = py(v.countryAxes()[i1]);
        diamond(g, cx, cy, 5, 0xFF000000);
        diamond(g, cx, cy, 4, UiKit.ACCENT);
        hover(cx - 4, cy - 4, 9, 9, List.of(Component.literal("⚑ " + own).withStyle(ChatFormatting.GOLD)));
        // Your own views: a cross
        if (!v.myIdeology().isEmpty()) {
            int dx = px(v.myAxes()[i0]), dy = py(v.myAxes()[i1]);
            g.fill(dx - 3, dy, dx + 4, dy + 1, UiKit.GOOD);
            g.fill(dx, dy - 3, dx + 1, dy + 4, UiKit.GOOD);
            hover(dx - 3, dy - 3, 7, 7, List.of(Component.translatable("gui.politicsmod.ideology.you").withStyle(ChatFormatting.GREEN)));
        }
    }

    // ── Zones of the dynamic mode ────────────────────────────────────────

    private static final int CELL = 3;
    private int[] zoneColors, zoneIds;
    private String zoneKey = "";

    /** Value on an axis at a screen offset of the compass. */
    private int valueAtX(int sx) {
        return Math.max(Axis.MIN, Math.min(Axis.MAX, Axis.MIN + (sx - mapX - 3) * (Axis.MAX - Axis.MIN) / Math.max(1, size - 7)));
    }

    private int valueAtY(int sy) {
        return Math.max(Axis.MIN, Math.min(Axis.MAX, Axis.MAX - (sy - mapY - 3) * (Axis.MAX - Axis.MIN) / Math.max(1, size - 7)));
    }

    /** The country's position with the two compass axes replaced by the point under the mouse. */
    private int[] pointAt(IdeologyView v, double mx, double my) {
        int[] p = v.countryAxes().clone();
        p[PAIRS[pair][0].ordinal()] = valueAtX((int) mx);
        p[PAIRS[pair][1].ordinal()] = valueAtY((int) my);
        return p;
    }

    /** The zones on the shown pair of axes, the other two axes held at the country's position. */
    private void renderZones(GuiGraphics g, IdeologyView v, int i0, int i1) {
        int cells = (size - 2 + CELL - 1) / CELL;
        String key = pair + ":" + size + ":" + java.util.Arrays.toString(v.countryAxes()) + ":" + System.identityHashCode(v.ideologies());
        if (!key.equals(zoneKey) || zoneColors == null) {
            zoneKey = key;
            zoneColors = new int[cells * cells];
            zoneIds = new int[cells * cells];
            int[] p = v.countryAxes().clone();
            for (int cy = 0; cy < cells; cy++) {
                for (int cx = 0; cx < cells; cx++) {
                    p[i0] = valueAtX(mapX + 1 + cx * CELL + CELL / 2);
                    p[i1] = valueAtY(mapY + 1 + cy * CELL + CELL / 2);
                    IdeologyView.Entry e = v.zoneAt(p);
                    zoneColors[cy * cells + cx] = e == null ? 0 : 0x50000000 | e.color();
                    zoneIds[cy * cells + cx] = e == null ? -1 : v.ideologies().indexOf(e);
                }
            }
        }
        for (int cy = 0; cy < cells; cy++) {
            for (int cx = 0; cx < cells; cx++) {
                int color = zoneColors[cy * cells + cx];
                if (color == 0) continue;
                int sx = mapX + 1 + cx * CELL, sy = mapY + 1 + cy * CELL;
                g.fill(sx, sy, Math.min(sx + CELL, mapX + size - 1), Math.min(sy + CELL, mapY + size - 1), color);
            }
        }
        // Borders between zones
        for (int cy = 0; cy < cells; cy++) {
            for (int cx = 0; cx < cells; cx++) {
                int id = zoneIds[cy * cells + cx];
                int sx = mapX + 1 + cx * CELL, sy = mapY + 1 + cy * CELL;
                if (cx + 1 < cells && zoneIds[cy * cells + cx + 1] != id) {
                    g.fill(sx + CELL - 1, sy, sx + CELL, Math.min(sy + CELL, mapY + size - 1), 0x60000000);
                }
                if (cy + 1 < cells && zoneIds[(cy + 1) * cells + cx] != id) {
                    g.fill(sx, sy + CELL - 1, Math.min(sx + CELL, mapX + size - 1), sy + CELL, 0x60000000);
                }
            }
        }
    }

    /** Name, where the zone lies, and how many hold it. */
    private static List<Component> zoneLines(IdeologyView.Entry e) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(e.name()).withStyle(s -> s.withColor(e.color())));
        if (!e.desc().isEmpty()) lines.add(Component.translatable(e.desc()).withStyle(ChatFormatting.GRAY));
        for (Component c : net.krona.politicsmod.ideology.Zones.describe(e.min(), e.max())) {
            lines.add(c.copy().withStyle(ChatFormatting.GRAY));
        }
        if (e.players() + e.villagers() > 0) lines.add(Component.translatable("gui.politicsmod.ideology.supporters",
                e.players(), e.villagers()).withStyle(ChatFormatting.AQUA));
        return lines;
    }

    private static void diamond(GuiGraphics g, int x, int y, int r, int color) {
        for (int i = -r; i <= r; i++) {
            int half = r - Math.abs(i);
            g.fill(x - half, y + i, x + half + 1, y + i + 1, color);
        }
    }

    private Component ideologyName(IdeologyView v, String id) {
        IdeologyView.Entry e = v.entry(id);
        return e == null ? Component.literal("—") : Component.translatable(e.name()).withStyle(s -> s.withColor(e.color()));
    }

    private void renderCountry(GuiGraphics g, IdeologyView v) {
        UiKit.card(g, rx, y, rw, 74);
        MutableComponent head = ideologyName(v, v.ideology()).copy().withStyle(ChatFormatting.BOLD);
        if (!v.official().isEmpty()) head.append(Component.literal(" ★").withStyle(ChatFormatting.GOLD));
        Component agree = v.agreement() < 0 ? Component.literal("") : Component.literal("☺ " + v.agreement() + "%");
        UiKit.text(g, font, head, rx + 5, y + 4, rw - font.width(agree) - 14, UiKit.TEXT);
        int agreeColor = v.agreement() >= 60 ? UiKit.GOOD : v.agreement() <= 30 ? UiKit.BAD : UiKit.WARN;
        UiKit.textRight(g, font, agree, rx + rw - 5, y + 4, agreeColor);

        List<Component> headLines = new ArrayList<>();
        IdeologyView.Entry own = v.entry(v.ideology());
        if (own != null) {
            headLines.add(Component.translatable(v.official().isEmpty()
                    ? v.dynamic() ? "gui.politicsmod.ideology.zone_unofficial" : "gui.politicsmod.ideology.unofficial"
                    : "gui.politicsmod.ideology.is_official").withStyle(ChatFormatting.GOLD));
            if (v.dynamic()) headLines.add(Component.translatable("gui.politicsmod.ideology.dynamic_effects")
                    .withStyle(ChatFormatting.GRAY));
            for (Line l : v.countryEffects()) headLines.add(l.styled());
        }
        if (v.agreement() >= 0) headLines.add(Component.translatable("gui.politicsmod.ideology.agreement", v.agreement())
                .withStyle(ChatFormatting.GRAY));
        else headLines.add(Component.translatable("gui.politicsmod.ideology.agreement_unknown").withStyle(ChatFormatting.GRAY));
        hover(rx, y, rw, 15, headLines);

        // The four axes: pole names around a bar centred on zero
        int barW = Math.max(40, rw / 3);
        int barX = rx + (rw - barW) / 2;
        int labelW = barX - rx - 8;
        for (Axis a : Axis.values()) {
            int ay = y + 17 + a.ordinal() * 14;
            int value = v.countryAxes()[a.ordinal()];
            UiKit.text(g, font, Component.translatable(a.poleKey(false)), rx + 5, ay, labelW, value < 0 ? UiKit.TEXT : UiKit.TEXT_MUTED);
            Component high = Component.translatable(a.poleKey(true));
            int highW = Math.min(labelW, font.width(high));
            g.drawString(font, UiKit.fit(font, high, labelW), rx + rw - 5 - highW, ay, value > 0 ? UiKit.TEXT : UiKit.TEXT_MUTED, false);
            g.fill(barX, ay + 2, barX + barW, ay + 6, 0xFF101216);
            int mid = barX + barW / 2;
            int mark = barX + (value - Axis.MIN) * (barW - 1) / (Axis.MAX - Axis.MIN);
            g.fill(Math.min(mid, mark), ay + 2, Math.max(mid, mark) + 1, ay + 6, UiKit.ACCENT_DARK);
            g.fill(mid, ay + 1, mid + 1, ay + 7, UiKit.TEXT_MUTED);
            g.fill(mark - 1, ay, mark + 2, ay + 8, UiKit.ACCENT);

            Breakdown trend = a.ordinal() < v.trends().size() ? v.trends().get(a.ordinal()) : Breakdown.EMPTY;
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable(a.nameKey()).append(": " + UiKit.signed(value)).withStyle(ChatFormatting.WHITE));
            int total = trend.total();
            lines.add(Component.translatable("gui.politicsmod.ideology.trend",
                    Breakdown.format(Math.abs(total), 10).replace("+", ""), Component.translatable(a.poleKey(total >= 0)))
                    .withStyle(ChatFormatting.GRAY));
            for (Breakdown.Part part : trend.parts()) {
                lines.add(part.label().copy().withStyle(ChatFormatting.GRAY).append(": ")
                        .append(Component.literal(Breakdown.format(Math.abs(part.value()), 10).replace("+", "") + " → ").withStyle(ChatFormatting.AQUA))
                        .append(Component.translatable(a.poleKey(part.value() > 0)).withStyle(ChatFormatting.AQUA)));
            }
            hover(rx, ay - 2, rw, 13, lines);
        }
    }

    private void renderList(GuiGraphics g, int mx, int my, IdeologyView v) {
        List<IdeologyView.Entry> list = entries(v);
        scroll = clampScroll(scroll, list.size(), listRows);
        int people = 0;
        for (IdeologyView.Entry e : list) people += e.players() + e.villagers();
        for (int i = 0; i < Math.min(listRows, list.size() - scroll); i++) {
            IdeologyView.Entry e = list.get(i + scroll);
            int ry = listTop + i * ROW;
            UiKit.row(g, rx, ry, rw, ROW, e.id().equals(selected), UiKit.inside(mx, my, rx, ry, rw, ROW));
            g.fill(rx + 2, ry + 2, rx + 8, ry + 8, 0xFF000000 | e.color());
            MutableComponent name = Component.translatable(e.name());
            if (e.id().equals(v.official())) name.append(Component.literal(" ★").withStyle(ChatFormatting.GOLD));
            int count = e.players() + e.villagers();
            int share = people == 0 ? 0 : count * 100 / people;
            UiKit.text(g, font, name, rx + 11, ry + 2, rw - 78, e.open() ? UiKit.TEXT : UiKit.TEXT_DIM);
            UiKit.progress(g, rx + rw - 62, ry + 3, 30, 4, share / 100f, 0xFF000000 | e.color());
            UiKit.textRight(g, font, Component.literal(share + "%"), rx + rw - 3, ry + 2, count == 0 ? UiKit.TEXT_MUTED : UiKit.TEXT_DIM);

            List<Component> lines;
            if (e.min() != null) {
                lines = zoneLines(e);
            } else {
                lines = new ArrayList<>();
                lines.add(Component.translatable(e.name()).withStyle(s -> s.withColor(e.color())));
                lines.add(Component.translatable(e.desc()).withStyle(ChatFormatting.GRAY));
                for (Line l : e.effects()) lines.add(l.styled());
                lines.add(Component.translatable("gui.politicsmod.ideology.supporters", e.players(), e.villagers())
                        .withStyle(ChatFormatting.AQUA));
            }
            hover(rx, ry, rw, ROW, lines);
        }
        // A thin scroll bar when the list is longer than the space
        if (list.size() > listRows) {
            int track = listRows * ROW;
            int thumb = Math.max(6, track * listRows / list.size());
            int ty = listTop + (track - thumb) * scroll / (list.size() - listRows);
            g.fill(rx + rw, ty, rx + rw + 1, ty + thumb, UiKit.TEXT_MUTED);
        }
    }

    private void renderMine(GuiGraphics g, IdeologyView v) {
        int ly = y + h - 26;
        Component line = v.myIdeology().isEmpty()
                ? Component.translatable("gui.politicsmod.ideology.no_views").withStyle(ChatFormatting.GRAY)
                : Component.translatable("gui.politicsmod.ideology.your_views", ideologyName(v, v.myIdeology()));
        UiKit.text(g, font, line, rx, ly, rw, UiKit.TEXT);
    }

    private void buttonHints(IdeologyView v) {
        if (v.testMinutes() > 0) {
            btnTest.tooltip(Component.translatable("gui.politicsmod.ideology.wait", v.testMinutes()));
            btnChoose.tooltip(Component.translatable("gui.politicsmod.ideology.wait", v.testMinutes()));
        } else {
            btnTest.tooltip(Component.translatable("gui.politicsmod.ideology.test_hint"));
            btnChoose.tooltip(Component.translatable("gui.politicsmod.ideology.choose_hint"));
        }
        btnProclaim.tooltip(v.proclaimMinutes() > 0
                ? Component.translatable("gui.politicsmod.ideology.wait", v.proclaimMinutes())
                : selected.equals(v.official()) ? Component.translatable("gui.politicsmod.ideology.abandon_hint")
                : Component.translatable("gui.politicsmod.ideology.proclaim_hint", v.proclaimCost()));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        CountryDetailsPayload d = details();
        if (d == null) return false;
        IdeologyView v = d.ideology();
        if (UiKit.inside(mx, my, rx, listTop, rw, listRows * ROW)) {
            List<IdeologyView.Entry> list = entries(v);
            int index = scroll + (int) ((my - listTop) / ROW);
            if (index < list.size()) selected = list.get(index).id();
            update();
            return true;
        }
        if (UiKit.inside(mx, my, mapX, mapY, size, size)) {
            // Clicking near an ideology on the compass selects it; in the dynamic mode, the zone under the mouse
            if (v.dynamic()) {
                IdeologyView.Entry zone = v.zoneAt(pointAt(v, mx, my));
                if (zone != null) selected = zone.id();
                update();
                return true;
            }
            int i0 = PAIRS[pair][0].ordinal(), i1 = PAIRS[pair][1].ordinal();
            for (IdeologyView.Entry e : v.ideologies()) {
                if (Math.abs(px(e.position()[i0]) - mx) <= 4 && Math.abs(py(e.position()[i1]) - my) <= 4) selected = e.id();
            }
            update();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        scroll -= (int) Math.signum(delta);
        CountryDetailsPayload d = details();
        if (d != null) scroll = clampScroll(scroll, d.ideology().choices().size(), listRows);
        return true;
    }
}
