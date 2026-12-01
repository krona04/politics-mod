package net.krona.politicsmod.client;

import net.krona.politicsmod.client.ui.FlatButton;
import net.krona.politicsmod.client.ui.PoliticsScreen;
import net.krona.politicsmod.client.ui.UiKit;
import net.krona.politicsmod.ideology.IdeologyTest;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.Arrays;

/**
 * The political test: one statement at a time with five answers. After the last one the answers go to the server,
 * which works out the position, and the dashboard comes back.
 */
public class IdeologyTestScreen extends PoliticsScreen {

    private static final int PW = 280, PH = 212;

    private final CountryDashboardScreen parent;
    private final int[] answers = new int[IdeologyTest.STATEMENTS.size()];
    private int index = 0;
    private int px, py;

    /** From a tribune: the test without the dashboard behind it. */
    public static void openAlone() {
        net.minecraft.client.Minecraft.getInstance().setScreen(new IdeologyTestScreen(null));
    }

    public IdeologyTestScreen(CountryDashboardScreen parent) {
        super(Component.translatable("gui.politicsmod.ideology.test_title"));
        this.parent = parent;
        Arrays.fill(answers, -1);
    }

    @Override
    protected void init() {
        super.init();
        px = (width - PW) / 2;
        py = (height - PH) / 2;
        // "Strongly agree" at the top, as people read it
        for (int i = 0; i < IdeologyTest.ANSWERS; i++) {
            int answer = IdeologyTest.ANSWERS - 1 - i;
            addRenderableWidget(new FlatButton(px + 30, py + 76 + i * 20, PW - 60, 17,
                    Component.translatable("gui.politicsmod.ideology.answer." + answer),
                    answers[index] == answer ? FlatButton.Style.PRIMARY : FlatButton.Style.NORMAL, () -> answer(answer)));
        }
        FlatButton back = addRenderableWidget(new FlatButton(px + 12, py + PH - 24, 70, 16,
                Component.translatable("gui.back"), () -> {
            index--;
            rebuildWidgets();
        }));
        back.active = index > 0;
        addRenderableWidget(new FlatButton(px + PW - 82, py + PH - 24, 70, 16, Component.translatable("gui.cancel"), this::onClose));
    }

    private void answer(int answer) {
        answers[index] = answer;
        if (index + 1 < answers.length) {
            index++;
            rebuildWidgets();
            return;
        }
        StringBuilder all = new StringBuilder();
        for (int a : answers) all.append(a);
        onClose();
        if (parent != null) parent.runCommand("politicsmod ideology test " + all);
        else if (minecraft != null && minecraft.player != null) minecraft.player.connection.sendCommand("politicsmod ideology test " + all);
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        UiKit.panel(g, px, py, PW, PH);
        g.drawCenteredString(font, title.copy().withStyle(ChatFormatting.BOLD), px + PW / 2, py + 9, UiKit.ACCENT);
        UiKit.textRight(g, font, Component.literal((index + 1) + "/" + answers.length), px + PW - 10, py + 22, UiKit.TEXT_MUTED);
        UiKit.progress(g, px + 12, py + 24, PW - 60, 4, index / (float) answers.length, UiKit.ACCENT);
        Component statement = Component.translatable(IdeologyTest.STATEMENTS.get(index).key());
        int lines = Math.min(4, UiKit.lines(font, statement, PW - 30));
        int ty = py + 33 + (40 - lines * 10) / 2;
        for (var line : font.split(statement, PW - 30).subList(0, lines)) {
            g.drawString(font, line, px + (PW - font.width(line)) / 2, ty, UiKit.TEXT, false);
            ty += 10;
        }
    }
}
