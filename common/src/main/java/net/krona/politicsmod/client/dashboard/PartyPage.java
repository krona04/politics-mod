package net.krona.politicsmod.client.dashboard;

import net.krona.politicsmod.client.CountryDashboardScreen;
import net.krona.politicsmod.client.ui.FlatButton;
import net.krona.politicsmod.client.ui.NamePromptScreen;
import net.krona.politicsmod.client.ui.UiKit;
import net.krona.politicsmod.ideology.IdeologyView;
import net.krona.politicsmod.network.CountryDetailsPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** The country's parties: the list on the left, the selected one with its members on the right. */
class PartyPage extends DashboardTab {

    private static final int ROW = 22;
    private static final int MEMBER_ROW = 11;

    private int lw, rx, rw, listRows, memberRows;
    private int scroll = 0, memberScroll = 0;
    private String selected = "", selectedMember = "";
    /** Ideology of the party about to be founded. */
    private int ideologyIndex = -1;
    private FlatButton btnCreate, btnIdeology, btnJoin, btnLeave, btnDisband, btnKick;

    PartyPage(CountryDashboardScreen screen) {
        super(screen);
    }

    @Override
    public Component title() {
        return Component.translatable("gui.politicsmod.politics.page.parties");
    }

    @Override
    protected void addWidgets() {
        lw = (w - 6) / 2;
        rx = x + lw + 6;
        rw = w - lw - 6;
        int by = y + h - 15;
        listRows = Math.max(1, (by - 36 - (y + 11)) / ROW);

        // Founding: pick the ideology, then name the party
        btnIdeology = add(new FlatButton(x, by - 17, lw, 15, Component.empty(), () -> {
            IdeologyView v = view();
            if (v == null || v.choices().isEmpty()) return;
            ideologyIndex = (ideologyIndex(v) + 1) % v.choices().size();
            update();
        }).tooltip(Component.translatable("gui.politicsmod.party.ideology_hint")));
        btnCreate = add(new FlatButton(x, by, lw, 15, Component.translatable("gui.politicsmod.party.create"),
                FlatButton.Style.PRIMARY, this::create));

        int half = (rw - 2) / 2;
        btnJoin = add(new FlatButton(rx, by, half, 15, Component.translatable("gui.politicsmod.party.join"), FlatButton.Style.PRIMARY,
                () -> screen.runCommand("politicsmod party join " + selected)));
        btnLeave = add(new FlatButton(rx, by, half, 15, Component.translatable("gui.politicsmod.party.leave"),
                () -> screen.runCommand("politicsmod party leave")));
        btnDisband = add(new FlatButton(rx + half + 2, by, rw - half - 2, 15, Component.translatable("gui.politicsmod.party.disband"),
                FlatButton.Style.DANGER, () -> screen.runCommand("politicsmod party disband " + selected)));
        btnKick = add(new FlatButton(rx, by - 17, rw, 15, Component.translatable("gui.politicsmod.party.kick"), () -> {
            screen.runCommand("politicsmod party kick " + selectedMember);
            selectedMember = "";
        }));
        memberRows = Math.max(1, (by - 19 - (y + 48)) / MEMBER_ROW);
    }

    private IdeologyView view() {
        CountryDetailsPayload d = details();
        return d == null ? null : d.ideology();
    }

    private int ideologyIndex(IdeologyView v) {
        if (ideologyIndex < 0 || ideologyIndex >= v.choices().size()) {
            ideologyIndex = 0;
            for (int i = 0; i < v.choices().size(); i++) {
                if (v.choices().get(i).id().equals(v.myIdeology())) ideologyIndex = i;
            }
        }
        return ideologyIndex;
    }

    private void create() {
        IdeologyView v = view();
        if (v == null || v.choices().isEmpty()) return;
        String ideology = v.choices().get(ideologyIndex(v)).id();
        Component title = Component.translatable("gui.politicsmod.party.create");
        Minecraft.getInstance().setScreen(new NamePromptScreen(title, title, Component.translatable("gui.politicsmod.party.name"),
                Component.translatable("gui.politicsmod.party.name_hint"), title) {
            @Override
            protected void submit(String name) {
                // The command runs after the dashboard is back
                pendingName = name;
            }

            private String pendingName;

            @Override
            public void onClose() {
                minecraft.setScreen(screen);
                if (pendingName != null) screen.runCommand("politicsmod party create " + ideology + " " + pendingName);
            }
        });
    }

    private static IdeologyView.PartyView party(IdeologyView v, String name) {
        for (IdeologyView.PartyView p : v.parties()) if (p.name().equals(name)) return p;
        return null;
    }

    private static List<IdeologyView.Person> members(IdeologyView v, String party) {
        List<IdeologyView.Person> list = new ArrayList<>();
        for (IdeologyView.Person p : v.people()) if (p.party().equals(party)) list.add(p);
        return list;
    }

    @Override
    public void update() {
        if (btnCreate == null) return;
        IdeologyView v = view();
        if (v == null) {
            btnCreate.visible = btnIdeology.visible = btnJoin.visible = btnLeave.visible = btnDisband.visible = btnKick.visible = false;
            return;
        }
        boolean member = false;
        for (IdeologyView.PartyView p : v.parties()) member |= p.mine();
        if (party(v, selected) == null) {
            selected = "";
            for (IdeologyView.PartyView p : v.parties()) if (selected.isEmpty() || p.mine()) selected = p.name();
        }
        IdeologyView.PartyView p = party(v, selected);

        btnCreate.visible = btnIdeology.visible = !member;
        btnCreate.active = v.parties().size() < v.maxParties() && !v.choices().isEmpty();
        btnCreate.tooltip(Component.translatable("gui.politicsmod.party.create_hint", v.partyCost()));
        if (!v.choices().isEmpty()) {
            IdeologyView.Entry e = v.choices().get(ideologyIndex(v));
            btnIdeology.setMessage(Component.translatable(e.name()).append(" ▸"));
        }
        btnJoin.visible = p != null && !member;
        btnLeave.visible = p != null && p.mine();
        btnDisband.visible = p != null && (p.leads() || screen.isLeader());
        boolean kickable = false;
        if (p != null && p.leads() && !selectedMember.isEmpty() && !selectedMember.equals(p.leader())) {
            for (IdeologyView.Person m : members(v, p.name())) kickable |= m.name().equals(selectedMember);
        }
        btnKick.visible = kickable;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        IdeologyView v = view();
        if (v == null) {
            loading(g);
            return;
        }
        UiKit.section(g, font, Component.translatable("gui.politicsmod.party.list", v.parties().size(), v.maxParties()), x, y);
        if (v.parties().isEmpty()) {
            UiKit.wrap(g, font, Component.translatable("gui.politicsmod.party.none"), x, y + 14, lw, 4, UiKit.TEXT_MUTED);
        }
        scroll = clampScroll(scroll, v.parties().size(), listRows);
        for (int i = 0; i < Math.min(listRows, v.parties().size() - scroll); i++) {
            IdeologyView.PartyView p = v.parties().get(i + scroll);
            int ry = y + 11 + i * ROW;
            UiKit.card(g, x, ry, lw, ROW - 2);
            UiKit.row(g, x + 1, ry + 1, lw - 2, ROW - 4, p.name().equals(selected), UiKit.inside(mx, my, x, ry, lw, ROW - 2));
            IdeologyView.Entry e = v.entry(p.ideology());
            g.fill(x, ry, x + 3, ry + ROW - 2, 0xFF000000 | (e == null ? 0xAAAAAA : e.color()));
            Component count = Component.literal("☺ " + p.members());
            UiKit.text(g, font, Component.literal((p.mine() ? "✔ " : "") + p.name()), x + 7, ry + 2, lw - font.width(count) - 16,
                    p.mine() ? UiKit.GOOD : UiKit.TEXT);
            UiKit.textRight(g, font, count, x + lw - 4, ry + 2, UiKit.TEXT_DIM);
            UiKit.text(g, font, e == null ? Component.literal("?") : Component.translatable(e.name()), x + 7, ry + 11, lw - 12,
                    UiKit.TEXT_DIM);
        }
        renderSelected(g, mx, my, v);
    }

    private void renderSelected(GuiGraphics g, int mx, int my, IdeologyView v) {
        IdeologyView.PartyView p = party(v, selected);
        if (p == null) return;
        UiKit.section(g, font, Component.literal(p.name()).withStyle(ChatFormatting.BOLD), rx, y);
        IdeologyView.Entry e = v.entry(p.ideology());
        if (e != null) {
            UiKit.text(g, font, Component.translatable(e.name()).withStyle(s -> s.withColor(e.color())), rx, y + 12, rw, UiKit.TEXT);
            hover(rx, y + 11, rw, 10, List.of(Component.translatable(e.desc()).withStyle(ChatFormatting.GRAY)));
        }
        UiKit.text(g, font, Component.translatable("gui.politicsmod.party.leader", p.leader()), rx, y + 23, rw, UiKit.TEXT_DIM);
        UiKit.text(g, font, Component.translatable("gui.politicsmod.party.last_votes", p.lastVotes()), rx, y + 34, rw, UiKit.TEXT_DIM);

        List<IdeologyView.Person> members = members(v, p.name());
        memberScroll = clampScroll(memberScroll, members.size(), memberRows);
        for (int i = 0; i < Math.min(memberRows, members.size() - memberScroll); i++) {
            IdeologyView.Person m = members.get(i + memberScroll);
            int ry = y + 48 + i * MEMBER_ROW;
            UiKit.row(g, rx, ry, rw, MEMBER_ROW, m.name().equals(selectedMember), p.leads() && UiKit.inside(mx, my, rx, ry, rw, MEMBER_ROW));
            IdeologyView.Entry own = v.entry(m.ideology());
            if (own != null) g.fill(rx + 2, ry + 2, rx + 7, ry + 7, 0xFF000000 | own.color());
            UiKit.text(g, font, Component.literal((m.name().equals(p.leader()) ? "★ " : "") + m.name()), rx + 11, ry + 2, rw - 14,
                    UiKit.TEXT);
            if (own != null) hover(rx, ry, rw, MEMBER_ROW, List.of(Component.translatable(own.name())));
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        IdeologyView v = view();
        if (v == null) return false;
        if (UiKit.inside(mx, my, x, y + 11, lw, listRows * ROW)) {
            int index = scroll + (int) ((my - y - 11) / ROW);
            if (index < v.parties().size()) {
                selected = v.parties().get(index).name();
                selectedMember = "";
                memberScroll = 0;
                update();
            }
            return true;
        }
        if (UiKit.inside(mx, my, rx, y + 48, rw, memberRows * MEMBER_ROW)) {
            List<IdeologyView.Person> members = members(v, selected);
            int index = memberScroll + (int) ((my - y - 48) / MEMBER_ROW);
            selectedMember = index < members.size() ? members.get(index).name() : "";
            update();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (mx >= rx) memberScroll -= (int) Math.signum(delta);
        else scroll -= (int) Math.signum(delta);
        if (memberScroll < 0) memberScroll = 0;
        if (scroll < 0) scroll = 0;
        return true;
    }
}
