package net.krona.politicsmod.client.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.krona.politicsmod.client.ClientHudSettings;
import net.krona.politicsmod.client.ui.FlatButton;
import net.krona.politicsmod.client.ui.PoliticsScreen;
import net.krona.politicsmod.client.ui.UiKit;
import net.krona.politicsmod.config.PoliticsConfig;
import net.krona.politicsmod.network.ConfigPayload;
import net.krona.politicsmod.network.ConfigRequestPayload;
import net.krona.politicsmod.network.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Every setting of the mod in one screen: the player's own (HUD, borders) and the server config.
 *
 * In a world the server values come from the server (ConfigRequestPayload / ConfigPayload); operators and the owner of
 * a singleplayer world may change them, everyone else only reads them. From the title screen the screen edits the local
 * config/politicsmod.json, which singleplayer worlds use. Opened from the mods list (Mod Menu on Fabric, the Config
 * button on NeoForge), from the HUD settings and with /politicsmod config.
 */
public class ConfigScreen extends PoliticsScreen {

    private static final String CLIENT = "client";
    private static final int ROW = 20, TAB = 12, SIDEBAR = 124, CONTROL = 96;

    /** The screen waiting for the server's answer. */
    private static ConfigScreen waiting;
    private static String lastSection = CLIENT;

    private final Screen parent;
    private final boolean remote;
    private final JsonObject defaults = JsonParser.parseString(PoliticsConfig.defaultsJson()).getAsJsonObject();
    private JsonObject values;
    private boolean canEdit = true;
    /** Changed values not yet saved, and texts of number fields that are not numbers (yet). */
    private final Map<String, JsonElement> changes = new LinkedHashMap<>();
    private final Map<String, String> drafts = new LinkedHashMap<>();
    private Component status;
    private int statusColor = UiKit.TEXT_DIM;
    private int scroll;

    private int px, py, pw, ph, listX, listY, listW, rows;
    private FlatButton btnSave;
    private final List<RowArea> areas = new ArrayList<>();

    private record RowArea(int y, List<Component> tooltip) {
    }

    public ConfigScreen(Screen parent) {
        super(Component.translatable("gui.politicsmod.config.title"));
        this.parent = parent;
        Minecraft mc = Minecraft.getInstance();
        this.remote = mc.level != null && mc.getConnection() != null;
        if (remote) {
            waiting = this;
            ModNetworking.toServer(new ConfigRequestPayload(""));
        } else {
            values = JsonParser.parseString(PoliticsConfig.toJson()).getAsJsonObject();
        }
    }

    /** /politicsmod config. */
    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new ConfigScreen(mc.screen));
    }

    /** The server's values or the result of saving. */
    public static void receive(ConfigPayload payload) {
        ConfigScreen screen = waiting;
        if (screen == null || Minecraft.getInstance().screen != screen) return;
        screen.values = JsonParser.parseString(payload.json()).getAsJsonObject();
        screen.canEdit = payload.canEdit();
        String message = payload.message();
        if (message.startsWith("!")) {
            screen.status(Component.translatable("gui.politicsmod.config.error", message.substring(1)), UiKit.BAD);
        } else if (!message.isEmpty()) {
            boolean saved = message.equals("gui.politicsmod.config.saved");
            if (saved) {
                screen.changes.clear();
                screen.drafts.clear();
            }
            screen.status(Component.translatable(message), saved ? UiKit.GOOD : UiKit.BAD);
        }
        screen.rebuild();
    }

    private void status(Component text, int color) {
        status = text;
        statusColor = color;
    }

    // ── Layout ───────────────────────────────────────────────────────────

    @Override
    protected void init() {
        super.init();
        pw = Math.min(width - 16, 440);
        ph = Math.min(height - 16, 280);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        listX = px + SIDEBAR + 8;
        listY = py + 22;
        listW = pw - SIDEBAR - 14;
        rows = Math.max(1, (ph - 22 - 40) / ROW);

        List<String> sections = sections();
        int ty = py + 22;
        for (String id : sections) {
            FlatButton tab = addRenderableWidget(new FlatButton(px + 5, ty, SIDEBAR - 2, TAB, sectionTitle(id), FlatButton.Style.TAB, () -> {
                lastSection = id;
                scroll = 0;
                rebuild();
            }));
            tab.selected(id.equals(lastSection));
            ty += TAB;
        }

        int by = py + ph - 19;
        addRenderableWidget(new FlatButton(px + pw - 6 - 70, by, 70, 15, Component.translatable("gui.done"), this::onClose));
        btnSave = addRenderableWidget(new FlatButton(px + pw - 6 - 70 - 4 - 80, by, 80, 15,
                Component.translatable("gui.politicsmod.config.save"), FlatButton.Style.PRIMARY, this::save));
        addRows();
        updateSave();
    }

    private List<String> sections() {
        List<String> list = new ArrayList<>();
        list.add(CLIENT);
        list.addAll(PoliticsConfig.SECTIONS);
        return list;
    }

    private static Component sectionTitle(String id) {
        return Component.translatable("config.politicsmod.section." + id);
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    private void updateSave() {
        btnSave.visible = !lastSection.equals(CLIENT);
        btnSave.active = canEdit && values != null && !changes.isEmpty() && drafts.isEmpty();
    }

    // ── Rows ─────────────────────────────────────────────────────────────

    private void addRows() {
        areas.clear();
        if (lastSection.equals(CLIENT)) {
            addClientRows();
            return;
        }
        if (values == null) return;
        List<PoliticsConfig.Entry> list = new ArrayList<>();
        for (PoliticsConfig.Entry e : PoliticsConfig.entries()) if (e.section().equals(lastSection)) list.add(e);
        scroll = Math.max(0, Math.min(scroll, list.size() - rows));
        for (int i = 0; i < Math.min(rows, list.size() - scroll); i++) addRow(list.get(i + scroll), listY + i * ROW);
    }

    private JsonElement value(String name) {
        JsonElement changed = changes.get(name);
        return changed != null ? changed : values.get(name);
    }

    private void set(String name, JsonElement value) {
        if (value.equals(values.get(name))) changes.remove(name);
        else changes.put(name, value);
        updateSave();
    }

    private void addRow(PoliticsConfig.Entry e, int y) {
        String name = e.name();
        int cx = listX + listW - CONTROL - 14;
        JsonElement current = value(name);
        Class<?> type = e.type();
        if (type == boolean.class) {
            boolean on = current != null && current.getAsBoolean();
            addRenderableWidget(new FlatButton(cx, y + 2, CONTROL, 15, onOff(on), () -> {
                set(name, new JsonPrimitive(!value(name).getAsBoolean()));
                rebuild();
            })).active = canEdit;
        } else if (e.choices().length > 0) {
            String now = current == null ? e.choices()[0] : current.getAsString();
            addRenderableWidget(new FlatButton(cx, y + 2, CONTROL, 15, choice(name, now), () -> {
                String[] all = e.choices();
                int i = 0;
                for (int k = 0; k < all.length; k++) if (all[k].equalsIgnoreCase(value(name).getAsString())) i = k;
                set(name, new JsonPrimitive(all[(i + 1) % all.length]));
                rebuild();
            })).active = canEdit;
        } else if (type == int.class || type == String.class) {
            boolean number = type == int.class;
            EditBox box = new EditBox(font, cx + 1, y + 3, CONTROL - 2, 13, Component.translatable("config.politicsmod." + name));
            box.setMaxLength(number ? 11 : 200);
            if (number) box.setFilter(s -> s.matches("-?\\d*"));
            box.setValue(drafts.containsKey(name) ? drafts.get(name) : current == null ? "" : current.getAsString());
            box.setEditable(canEdit);
            box.setResponder(text -> {
                if (!number) {
                    drafts.remove(name);
                    set(name, new JsonPrimitive(text));
                    return;
                }
                try {
                    set(name, new JsonPrimitive(Integer.parseInt(text)));
                    drafts.remove(name);
                } catch (NumberFormatException ex) {
                    drafts.put(name, text);
                }
                updateSave();
            });
            addRenderableWidget(box);
        } else {
            // A table (role permissions): only in the file
            FlatButton b = addRenderableWidget(new FlatButton(cx, y + 2, CONTROL, 15, Component.translatable("gui.politicsmod.config.in_file"), () -> {
            }));
            b.active = false;
            b.tooltip(Component.translatable("gui.politicsmod.config.in_file_hint"));
        }

        // Back to the default value
        JsonElement def = defaults.get(name);
        boolean isDefault = def != null && def.equals(value(name)) && !drafts.containsKey(name);
        FlatButton reset = addRenderableWidget(new FlatButton(listX + listW - 12, y + 2, 12, 15, Component.literal("↺"), () -> {
            drafts.remove(name);
            set(name, def);
            rebuild();
        }));
        reset.active = canEdit && def != null && !isDefault && (type == boolean.class || type == int.class || type == String.class);
        reset.tooltip(Component.translatable("gui.politicsmod.config.reset"));

        List<Component> tip = new ArrayList<>();
        tip.add(name(name).copy().withStyle(ChatFormatting.YELLOW));
        tip.add(Component.translatableWithFallback("config.politicsmod." + name + ".desc", e.doc()).withStyle(ChatFormatting.GRAY));
        if (def != null && (type == boolean.class || type == int.class || type == String.class)) {
            Component shown = type == boolean.class ? onOff(def.getAsBoolean())
                    : e.choices().length > 0 ? choice(name, def.getAsString()) : Component.literal(def.getAsString());
            tip.add(Component.translatable("gui.politicsmod.config.default", shown).withStyle(ChatFormatting.DARK_GRAY));
        }
        tip.add(Component.literal(name).withStyle(ChatFormatting.DARK_GRAY));
        areas.add(new RowArea(y, tip));
    }

    private static Component name(String field) {
        return Component.translatableWithFallback("config.politicsmod." + field, field);
    }

    private static Component onOff(boolean on) {
        return Component.translatable(on ? "options.on" : "options.off").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY);
    }

    private static Component choice(String field, String value) {
        return Component.translatableWithFallback("config.politicsmod." + field + "." + value, value);
    }

    /** The player's own settings: applied and saved at once. */
    private void addClientRows() {
        int y = listY;
        y = clientRow(y, "hudMode", () -> ClientHudSettings.mode().label(), () -> {
            ClientHudSettings.Mode[] all = ClientHudSettings.Mode.values();
            ClientHudSettings.set(all[(ClientHudSettings.mode().ordinal() + 1) % all.length], false);
        });
        y = clientRow(y, "hudPosition", () -> Component.literal(ClientHudSettings.position().arrow()), () -> {
            ClientHudSettings.Position[] all = ClientHudSettings.Position.values();
            ClientHudSettings.setPosition(all[(ClientHudSettings.position().ordinal() + 1) % all.length]);
        });
        y = clientRow(y, "hudStyle", () -> ClientHudSettings.style().label(), () -> {
            ClientHudSettings.Style[] all = ClientHudSettings.Style.values();
            ClientHudSettings.setStyle(all[(ClientHudSettings.style().ordinal() + 1) % all.length]);
        });
        y = clientRow(y, "hudScale", () -> Component.literal(ClientHudSettings.scale() + "%"), () -> {
            int[] all = ClientHudSettings.SCALES;
            int next = all[0];
            for (int i = 0; i < all.length; i++) if (all[i] == ClientHudSettings.scale()) next = all[(i + 1) % all.length];
            ClientHudSettings.setScale(next);
        });
        IntSupplier border = ClientHudSettings::borderStyle;
        clientRow(y, "borderStyle", () -> Component.translatable("command.politicsmod.borders.style."
                + (border.getAsInt() == 1 ? "walls" : border.getAsInt() == 2 ? "corners" : "lines")),
                () -> ClientHudSettings.setBorderStyle(ClientHudSettings.borderStyle() + 1));
    }

    private int clientRow(int y, String key, Supplier<Component> label, Runnable action) {
        addRenderableWidget(new FlatButton(listX + listW - CONTROL - 14, y + 2, CONTROL, 15, label.get(), () -> {
            action.run();
            rebuild();
        }));
        List<Component> tip = new ArrayList<>();
        tip.add(Component.translatable("config.politicsmod.client." + key).withStyle(ChatFormatting.YELLOW));
        tip.add(Component.translatable("config.politicsmod.client." + key + ".desc").withStyle(ChatFormatting.GRAY));
        areas.add(new RowArea(y, tip));
        return y + ROW;
    }

    private void save() {
        if (changes.isEmpty() || !drafts.isEmpty() || !canEdit) return;
        JsonObject delta = new JsonObject();
        changes.forEach(delta::add);
        if (remote) {
            waiting = this;
            ModNetworking.toServer(new ConfigRequestPayload(delta.toString()));
            return;
        }
        String error = PoliticsConfig.apply(delta.toString());
        if (error == null) {
            values = JsonParser.parseString(PoliticsConfig.toJson()).getAsJsonObject();
            changes.clear();
            status(Component.translatable("gui.politicsmod.config.saved"), UiKit.GOOD);
        } else {
            status(Component.translatable("gui.politicsmod.config.error", error), UiKit.BAD);
        }
        rebuild();
    }

    // ── Drawing ──────────────────────────────────────────────────────────

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        // Row names over the panel, after the widgets were placed
        if (lastSection.equals(CLIENT)) {
            String[] keys = {"hudMode", "hudPosition", "hudStyle", "hudScale", "borderStyle"};
            for (int i = 0; i < keys.length; i++) {
                label(g, Component.translatable("config.politicsmod.client." + keys[i]), listY + i * ROW, false, false);
            }
        } else if (values == null) {
            g.drawCenteredString(font, Component.translatable("gui.politicsmod.config.loading"), listX + listW / 2, listY + 30, UiKit.TEXT_DIM);
        } else {
            List<PoliticsConfig.Entry> list = new ArrayList<>();
            for (PoliticsConfig.Entry e : PoliticsConfig.entries()) if (e.section().equals(lastSection)) list.add(e);
            for (int i = 0; i < Math.min(rows, list.size() - scroll); i++) {
                String name = list.get(i + scroll).name();
                label(g, name(name), listY + i * ROW, changes.containsKey(name) || drafts.containsKey(name), drafts.containsKey(name));
            }
            if (list.size() > rows) {
                int track = rows * ROW, thumb = Math.max(8, track * rows / list.size());
                int ty = listY + (track - thumb) * scroll / Math.max(1, list.size() - rows);
                g.fill(listX + listW + 2, ty, listX + listW + 3, ty + thumb, UiKit.TEXT_MUTED);
            }
        }

        // Where the values live, or the result of saving
        Component line = status;
        int color = statusColor;
        if (line == null && !lastSection.equals(CLIENT)) {
            if (!changes.isEmpty() || !drafts.isEmpty()) {
                line = Component.translatable("gui.politicsmod.config.unsaved", changes.size() + drafts.size());
                color = UiKit.WARN;
            } else {
                line = Component.translatable(!canEdit ? "gui.politicsmod.config.read_only"
                        : remote ? "gui.politicsmod.config.server" : "gui.politicsmod.config.local");
                color = canEdit ? UiKit.TEXT_DIM : UiKit.WARN;
            }
        } else if (line == null) {
            line = Component.translatable("gui.politicsmod.config.client_note");
        }
        UiKit.text(g, font, line, listX, py + ph - 33, listW, color);

        for (RowArea a : areas) {
            if (UiKit.inside(mx, my, listX, a.y(), listW - CONTROL - 18, ROW)) {
                g.renderComponentTooltip(font, a.tooltip(), mx, my);
            }
        }
    }

    private void label(GuiGraphics g, Component text, int y, boolean changed, boolean invalid) {
        MutableComponent shown = text.copy();
        int color = invalid ? UiKit.BAD : changed ? UiKit.ACCENT : UiKit.TEXT;
        UiKit.text(g, font, shown, listX, y + 6, listW - CONTROL - 22, color);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        UiKit.panel(g, px, py, pw, ph);
        g.fill(px + 1, py + 1, px + SIDEBAR + 2, py + ph - 1, UiKit.SIDEBAR);
        g.drawString(font, UiKit.fit(font, Component.literal("PoliticsMod").withStyle(ChatFormatting.BOLD), SIDEBAR - 6), px + 7, py + 7, UiKit.ACCENT, false);
        Component section = sectionTitle(lastSection);
        g.drawString(font, section, listX, py + 7, UiKit.TEXT, false);
        for (int i = 0; i < rows; i++) {
            if (i % 2 == 1) g.fill(listX - 2, listY + i * ROW, listX + listW, listY + (i + 1) * ROW, 0x14FFFFFF);
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (UiKit.inside(mx, my, listX, listY, listW, rows * ROW) && !lastSection.equals(CLIENT)) {
            int before = scroll;
            scroll -= (int) Math.signum(dy);
            int count = 0;
            for (PoliticsConfig.Entry e : PoliticsConfig.entries()) if (e.section().equals(lastSection)) count++;
            scroll = Math.max(0, Math.min(scroll, count - rows));
            if (scroll != before) rebuild();
            return true;
        }
        return super.mouseScrolled(mx, my, dx, dy);
    }

    @Override
    public void onClose() {
        if (waiting == this) waiting = null;
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return !remote;
    }
}
