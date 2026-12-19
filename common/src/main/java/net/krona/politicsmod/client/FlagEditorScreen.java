package net.krona.politicsmod.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.krona.politicsmod.client.ui.FlatButton;
import net.krona.politicsmod.client.ui.PoliticsScreen;
import net.krona.politicsmod.client.ui.UiKit;
import net.krona.politicsmod.network.ModNetworking;
import net.krona.politicsmod.network.UpdateFlagPayload;
import net.krona.politicsmod.symbols.FlagDesign;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Consumer;

/**
 * The flag editor (0.5.3): a background, up to six pattern layers and an emblem, like banners, and the country's
 * motto. Click a row to pick what the palette colours. The flag is sent as a "pmflag:" design.
 */
public class FlagEditorScreen extends PoliticsScreen {
    private static final int W = 400, H = 216, ROW = 15, BTN = 13;
    private static final int PREVIEW_W = 144, PREVIEW_H = 96;
    private static final int BACKGROUND = -1, EMBLEM = 100;
    private static final int SWATCH_W = 14, SWATCH_H = 11, SWATCHES_PER_ROW = 10;

    private final Screen parent;
    private final String country;
    private final FlagDesign design;
    private final String oldFlag, oldMotto;
    private final Consumer<String> onFlagSaved, runCommand;
    private int target = BACKGROUND;
    private int px, py, cx, cw, paletteY;
    private EditBox motto;
    private String mottoDraft;

    public FlagEditorScreen(Screen parent, String country, String flag, String motto, Consumer<String> onFlagSaved,
                            Consumer<String> runCommand) {
        super(Component.translatable("gui.politicsmod.flag.title", country));
        this.parent = parent;
        this.country = country;
        this.oldFlag = flag == null ? "" : flag;
        this.oldMotto = motto == null ? "" : motto;
        this.mottoDraft = this.oldMotto;
        FlagDesign d = FlagDesign.parse(oldFlag);
        if (d == null) {
            d = new FlagDesign();
            d.layers.add(new FlagDesign.Layer(4, 0));
        }
        this.design = d;
        this.onFlagSaved = onFlagSaved;
        this.runCommand = runCommand;
    }

    @Override
    protected void init() {
        super.init();
        px = (width - W) / 2;
        py = (height - H) / 2;
        cx = px + 10 + PREVIEW_W + 10;
        cw = px + W - 10 - cx;
        int y = py + 22;

        addRenderableWidget(new FlatButton(cx, y, cw - 16, BTN, Component.translatable("gui.politicsmod.flag.background"),
                () -> select(BACKGROUND)).selected(target == BACKGROUND));
        y += ROW;
        for (int i = 0; i < design.layers.size(); i++) {
            final int layer = i;
            FlagDesign.Layer l = design.layers.get(i);
            addRenderableWidget(new FlatButton(cx, y, 12, BTN, Component.literal("◂"), () -> cyclePattern(layer, -1)));
            addRenderableWidget(new FlatButton(cx + 14, y, cw - 16 - 14 - 14 - 14, BTN,
                    Component.translatable("gui.politicsmod.flag.pattern." + FlagDesign.PATTERNS[l.pattern()]),
                    () -> select(layer)).selected(target == layer));
            addRenderableWidget(new FlatButton(cx + cw - 16 - 26, y, 12, BTN, Component.literal("▸"), () -> cyclePattern(layer, 1)));
            addRenderableWidget(new FlatButton(cx + cw - 16 - 12, y, 12, BTN, Component.literal("✕"), () -> removeLayer(layer))
                    .tooltip(Component.translatable("gui.politicsmod.flag.remove_layer")));
            y += ROW;
        }
        if (design.layers.size() < FlagDesign.MAX_LAYERS) {
            addRenderableWidget(new FlatButton(cx, y, cw - 16, BTN, Component.translatable("gui.politicsmod.flag.add_layer"),
                    this::addLayer));
            y += ROW;
        }
        addRenderableWidget(new FlatButton(cx, y, 12, BTN, Component.literal("◂"), () -> cycleEmblem(-1)));
        addRenderableWidget(new FlatButton(cx + 14, y, cw - 16 - 28, BTN, Component.translatable("gui.politicsmod.flag.emblem",
                Component.translatable("gui.politicsmod.flag.emblem." + FlagDesign.EMBLEMS[design.emblem])), () -> select(EMBLEM))
                .selected(target == EMBLEM));
        addRenderableWidget(new FlatButton(cx + cw - 16 - 12, y, 12, BTN, Component.literal("▸"), () -> cycleEmblem(1)));
        paletteY = py + 22 + ROW * 9 + 2;

        motto = addRenderableWidget(new EditBox(font, px + 11, py + 22 + PREVIEW_H + 20, PREVIEW_W - 2, 13,
                Component.translatable("gui.politicsmod.flag.motto")));
        motto.setMaxLength(net.krona.politicsmod.symbols.Symbols.MAX_MOTTO);
        motto.setValue(mottoDraft);
        motto.setResponder(v -> mottoDraft = v);

        int by = py + H - BTN - 8;
        Component save = Component.translatable("gui.politicsmod.flag.save");
        int sw = FlatButton.widthFor(save) + 10;
        addRenderableWidget(new FlatButton(px + W - 10 - sw, by, sw, BTN + 2, save, FlatButton.Style.PRIMARY, this::save));
        Component cancel = Component.translatable("gui.cancel");
        int cwb = FlatButton.widthFor(cancel) + 10;
        addRenderableWidget(new FlatButton(px + W - 10 - sw - 4 - cwb, by, cwb, BTN + 2, cancel, this::onClose));
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    private void select(int t) {
        target = t;
        rebuild();
    }

    private void cyclePattern(int layer, int dir) {
        FlagDesign.Layer l = design.layers.get(layer);
        int n = FlagDesign.PATTERNS.length;
        design.layers.set(layer, new FlagDesign.Layer(Math.floorMod(l.pattern() + dir, n), l.color()));
        target = layer;
        rebuild();
    }

    private void cycleEmblem(int dir) {
        design.emblem = Math.floorMod(design.emblem + dir, FlagDesign.EMBLEMS.length);
        target = EMBLEM;
        rebuild();
    }

    private void addLayer() {
        // A new layer takes a colour that stands out against the background
        int color = design.background == 0 ? 4 : 0;
        design.layers.add(new FlagDesign.Layer(0, color));
        target = design.layers.size() - 1;
        rebuild();
    }

    private void removeLayer(int layer) {
        design.layers.remove(layer);
        target = BACKGROUND;
        rebuild();
    }

    private int targetColor() {
        if (target == BACKGROUND) return design.background;
        if (target == EMBLEM) return design.emblemColor;
        return target >= 0 && target < design.layers.size() ? design.layers.get(target).color() : design.background;
    }

    private void setColor(int color) {
        if (target == BACKGROUND) design.background = color;
        else if (target == EMBLEM) design.emblemColor = color;
        else if (target >= 0 && target < design.layers.size()) {
            design.layers.set(target, new FlagDesign.Layer(design.layers.get(target).pattern(), color));
        }
    }

    private void save() {
        String flag = design.encode();
        if (!flag.equals(oldFlag)) {
            ModNetworking.toServer(new UpdateFlagPayload(country, flag));
            onFlagSaved.accept(flag);
        }
        String m = mottoDraft.trim();
        if (!m.equals(oldMotto)) runCommand.accept(m.isEmpty() ? "politicsmod motto clear" : "politicsmod motto set " + m);
        onClose();
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < FlagDesign.COLORS.length; i++) {
            int sx = cx + (i % SWATCHES_PER_ROW) * (SWATCH_W + 1), sy = paletteY + (i / SWATCHES_PER_ROW) * (SWATCH_H + 1);
            if (UiKit.inside(mx, my, sx, sy, SWATCH_W, SWATCH_H)) {
                setColor(i);
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        // The flag as it will look: drawn from the design every frame the design changes
        ResourceLocation tex = FlagTextureManager.getTexture(design.encode());
        g.fill(px + 9, py + 21, px + 11 + PREVIEW_W, py + 23 + PREVIEW_H, UiKit.CARD_BORDER);
        if (tex != null) {
            RenderSystem.setShaderTexture(0, tex);
            g.blit(tex, px + 10, py + 22, 0, 0, PREVIEW_W, PREVIEW_H, PREVIEW_W, PREVIEW_H);
        }
        UiKit.text(g, font, Component.translatable("gui.politicsmod.flag.motto"), px + 10, py + 22 + PREVIEW_H + 8, PREVIEW_W,
                UiKit.TEXT_DIM);

        // The colour of each row, at its right end
        int y = py + 22;
        swatch(g, cx + cw - 13, y, design.background);
        y += ROW;
        for (FlagDesign.Layer l : design.layers) {
            swatch(g, cx + cw - 13, y, l.color());
            y += ROW;
        }
        if (design.layers.size() < FlagDesign.MAX_LAYERS) y += ROW;
        swatch(g, cx + cw - 13, y, design.emblemColor);

        // The palette: colours the row picked above
        Component label = Component.translatable("gui.politicsmod.flag.palette", rowName());
        UiKit.text(g, font, label, cx, paletteY - 10, cw, UiKit.TEXT_DIM);
        for (int i = 0; i < FlagDesign.COLORS.length; i++) {
            int sx = cx + (i % SWATCHES_PER_ROW) * (SWATCH_W + 1), sy = paletteY + (i / SWATCHES_PER_ROW) * (SWATCH_H + 1);
            boolean chosen = i == targetColor();
            g.fill(sx, sy, sx + SWATCH_W, sy + SWATCH_H, chosen ? UiKit.ACCENT : UiKit.CARD_BORDER);
            g.fill(sx + 1, sy + 1, sx + SWATCH_W - 1, sy + SWATCH_H - 1, 0xFF000000 | FlagDesign.COLORS[i]);
            if (UiKit.inside(mx, my, sx, sy, SWATCH_W, SWATCH_H)) {
                g.renderTooltip(font, colorName(i), mx, my);
            }
        }
    }

    private void swatch(GuiGraphics g, int x, int y, int color) {
        g.fill(x, y, x + 13, y + BTN, UiKit.CARD_BORDER);
        g.fill(x + 1, y + 1, x + 12, y + BTN - 1, 0xFF000000 | FlagDesign.COLORS[color]);
    }

    private Component rowName() {
        if (target == BACKGROUND) return Component.translatable("gui.politicsmod.flag.background");
        if (target == EMBLEM) return Component.translatable("gui.politicsmod.flag.emblem." + FlagDesign.EMBLEMS[design.emblem]);
        if (target >= 0 && target < design.layers.size()) {
            return Component.translatable("gui.politicsmod.flag.pattern." + FlagDesign.PATTERNS[design.layers.get(target).pattern()]);
        }
        return Component.empty();
    }

    /** Dye colours take the game's own names; the four heraldic ones have their own. */
    private static Component colorName(int i) {
        String name = FlagDesign.COLOR_NAMES[i];
        return switch (name) {
            case "crimson", "gold", "forest", "navy" -> Component.translatable("gui.politicsmod.flag.color." + name);
            default -> Component.translatable("color.minecraft." + name);
        };
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        UiKit.panel(g, px, py, W, H);
        g.drawCenteredString(font, title.copy().withStyle(ChatFormatting.BOLD), px + W / 2, py + 7, UiKit.ACCENT);
    }
}
