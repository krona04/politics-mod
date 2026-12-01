package net.krona.politicsmod.client.dashboard;

import net.krona.politicsmod.client.CountryDashboardScreen;
import net.krona.politicsmod.client.ui.FlatButton;
import net.krona.politicsmod.network.CountryDetailsPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Politics: the government (laws and elections), ideologies and parties, each on its own page. */
public class PoliticsTab extends DashboardTab {

    private static final String[] PAGE_KEYS = {"government", "ideologies", "parties"};
    private static final int BAR_H = 17;

    /** The page that was open last time. */
    private static int page = 0;

    private final DashboardTab[] pages;
    private final FlatButton[] pageButtons = new FlatButton[PAGE_KEYS.length];

    public PoliticsTab(CountryDashboardScreen screen) {
        super(screen);
        pages = new DashboardTab[]{new GovernmentPage(screen), new IdeologyPage(screen), new PartyPage(screen)};
    }

    @Override
    public Component title() {
        return Component.translatable("gui.politicsmod.dashboard.tab.politics");
    }

    /** Without ideologies there is only the government page, and no page buttons. */
    private boolean paged() {
        CountryDetailsPayload d = details();
        return d == null || d.ideology().enabled();
    }

    private boolean builtPaged;

    @Override
    protected void addWidgets() {
        builtPaged = paged();
        if (!builtPaged) {
            page = 0;
            pages[0].init(font, x, y, w, h);
            return;
        }
        int bx = x;
        for (int i = 0; i < PAGE_KEYS.length; i++) {
            int index = i;
            Component label = Component.translatable("gui.politicsmod.politics.page." + PAGE_KEYS[i]);
            int bw = Math.min((w - 4) / PAGE_KEYS.length, Math.max(60, FlatButton.widthFor(label) + 6));
            pageButtons[i] = add(new FlatButton(bx, y, bw, 13, label, i == page ? FlatButton.Style.PRIMARY : FlatButton.Style.NORMAL, () -> {
                if (page == index) return;
                page = index;
                screen.rebuildTab();
            }));
            bx += bw + 2;
        }
        pages[page].init(font, x, y + BAR_H, w, h - BAR_H);
    }

    @Override
    public void update() {
        if (builtPaged != paged()) {
            screen.rebuildTab();
            return;
        }
        // init() of a page calls update() on it; this runs before the pages exist on the first call
        if (pages[page].font != null) pages[page].update();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        pages[page].beginRender();
        pages[page].render(g, mx, my, pt);
    }

    @Override
    public void renderOverlay(GuiGraphics g, int mx, int my) {
        pages[page].renderOverlay(g, mx, my);
        pages[page].renderHover(g, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        return pages[page].mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        return pages[page].mouseScrolled(mx, my, delta);
    }
}
