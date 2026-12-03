package com.buddymc.buddy.api.client.daydream;

import com.buddymc.buddy.api.client.screen.Nb;
import com.buddymc.buddy.api.client.screen.UiTheme;
import com.buddymc.buddy.api.client.ui.BuddyStyle;
import com.buddymc.buddy.api.client.ui.TextWrap;
import com.buddymc.buddy.api.client.ui.mc.McDrawSurface;
import com.buddymc.buddy.api.data.ModLanguageData.Keys;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * 白日梦的游戏内卡片:Y 键在「有 pending、没有权限征询」时开这一屏。
 *
 * <p>居中,不是右上角 HUD;每位同伴一张卡,纵向排,超出一屏可以滚轮/上下键翻。
 * 卡片只做两件事:把「去做」或「丢弃」发回 Runtime。点「去做」之前这条 Idea
 * 不会进主 reason,更不会执行——执行只由 Runtime 的主 reason 决定。
 *
 * <p>开/关这一屏不产生任何 LLM 调用;数据只在开屏前那一次刷新里拿。
 */
public final class DaydreamScreen extends Screen {

    private static final int PAD = 12;
    private static final int BTN_W = 72;
    private static final int BTN_H = 18;
    private static final int CARD_GAP = 8;
    /** 卡片里几个语义段之间的空隙(标题、为什么、证据……)。 */
    private static final int GROUP_GAP = 4;
    /** 正文和按钮行之间。 */
    private static final int BUTTON_GAP = 8;
    private static final int HEADER_H = 32;
    private static final int FOOTER_H = 20;
    /** 失败那句话停留多久。 */
    private static final long ERROR_MS = 4_000;

    private final List<DaydreamCards.Card> cards;
    private double scroll;
    private boolean busy;
    private String error;
    private long errorAt;

    public DaydreamScreen(List<DaydreamCards.Card> cards) {
        super(Component.translatable(Keys.DAYDREAM_TITLE));
        this.cards = new ArrayList<>(cards);
    }

    // ---- 排版 ----

    private int lineH() {
        return this.font.lineHeight + 2;
    }

    private int panelW() {
        return Math.min(380, Math.max(220, this.width - 32));
    }

    private int inner() {
        return panelW() - 2 * PAD;
    }

    private int contentTop() {
        return HEADER_H;
    }

    private int contentBottom() {
        return this.height - FOOTER_H;
    }

    /** 每张卡里的一行;{@code newGroup} 表示它另起一段,段前留 GROUP_GAP。 */
    private record Row(String text, Tone tone, boolean newGroup) {}

    private enum Tone { NAME, TITLE, WHY, EVIDENCE, SKETCH }

    private record Rect(int x, int y, int w, int h) {
        boolean hit(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private record Box(DaydreamCards.Card card, int x, int y, int w, int h, Rect accept, Rect reject) {}

    private List<Row> rows(DaydreamCards.Card card, int inner) {
        List<Row> rows = new ArrayList<>();
        rows.add(new Row(card.name(), Tone.NAME, false));
        wrapGroup(rows, card.title(), Tone.TITLE, true, inner);
        wrapGroup(rows, card.why(), Tone.WHY, true, inner);
        if (!card.evidence().isEmpty()) {
            rows.add(new Row(I18n.get(Keys.DAYDREAM_EVIDENCE), Tone.EVIDENCE, true));
            for (String evidence : card.evidence()) {
                wrapGroup(rows, "· " + evidence, Tone.EVIDENCE, false, inner);
            }
        }
        if (!card.sketch().isBlank()) {
            wrapGroup(rows, I18n.get(Keys.DAYDREAM_SKETCH, card.sketch()), Tone.SKETCH, true, inner);
        }
        return rows;
    }

    private void wrapGroup(List<Row> rows, String text, Tone tone, boolean newGroup, int inner) {
        if (text == null || text.isBlank()) {
            return;
        }
        boolean first = true;
        for (String line : TextWrap.wrap(text, inner, this.font::width, 0)) {
            rows.add(new Row(line, tone, first && newGroup));
            first = false;
        }
    }

    private int cardHeight(DaydreamCards.Card card, int inner) {
        int used = 0;
        boolean first = true;
        for (Row row : rows(card, inner)) {
            if (!first && row.newGroup()) {
                used += GROUP_GAP;
            }
            used += lineH();
            first = false;
        }
        used += BUTTON_GAP + BTN_H;
        return PAD + used + PAD;
    }

    private int cardsHeight() {
        int inner = inner();
        int total = 0;
        for (DaydreamCards.Card card : cards) {
            total += cardHeight(card, inner) + CARD_GAP;
        }
        return cards.isEmpty() ? 0 : total - CARD_GAP;
    }

    private double maxScroll() {
        return Math.max(0, cardsHeight() - (contentBottom() - contentTop()));
    }

    private List<Box> layoutCards() {
        List<Box> boxes = new ArrayList<>();
        int panelW = panelW();
        int inner = inner();
        int x = (this.width - panelW) / 2;
        int y = contentTop() - (int) Math.round(scroll);
        for (DaydreamCards.Card card : cards) {
            int h = cardHeight(card, inner);
            int acceptX = x + PAD + inner - BTN_W;
            int rejectX = acceptX - 6 - BTN_W;
            int buttonY = y + h - PAD - BTN_H;
            boxes.add(new Box(card, x, y, panelW, h,
                    new Rect(acceptX, buttonY, BTN_W, BTN_H),
                    new Rect(rejectX, buttonY, BTN_W, BTN_H)));
            y += h + CARD_GAP;
        }
        return boxes;
    }

    // ---- 画面 ----

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (cards.isEmpty()) {
            onClose();
            return;
        }
        clampScroll();
        UiTheme theme = UiTheme.current();

        g.fill(0, 0, this.width, this.height, 0x66000000);
        String title = I18n.get(Keys.DAYDREAM_TITLE);
        Nb.text(g, this.font, title, (this.width - this.font.width(title)) / 2, 8, 0xFFFFFFFF);
        String hint = I18n.get(Keys.DAYDREAM_HINT);
        Nb.text(g, this.font, hint, (this.width - this.font.width(hint)) / 2, 20, 0xB0FFFFFF);

        g.enableScissor(0, contentTop(), this.width, contentBottom());
        for (Box box : layoutCards()) {
            if (box.y() + box.h() < contentTop() || box.y() > contentBottom()) {
                continue;
            }
            drawCard(g, theme, box, mouseX, mouseY);
        }
        g.disableScissor();

        if (error != null) {
            if (System.currentTimeMillis() - errorAt > ERROR_MS) {
                error = null;
            } else {
                String message = Nb.clip(this.font, error, this.width - 24);
                Nb.text(g, this.font, message,
                        (this.width - this.font.width(message)) / 2, this.height - 14, theme.fail());
            }
        }
    }

    private void drawCard(GuiGraphics g, UiTheme theme, Box box, int mouseX, int mouseY) {
        BuddyStyle.box(new McDrawSurface(g, this.font),
                box.x(), box.y(), box.w(), box.h(), theme.band(), theme.aiBorder());
        int x = box.x() + PAD;
        int inner = box.w() - 2 * PAD;
        int y = box.y() + PAD;
        boolean first = true;
        for (Row row : rows(box.card(), inner)) {
            if (!first && row.newGroup()) {
                y += GROUP_GAP;
            }
            if (row.tone() == Tone.NAME) {
                String risk = I18n.get(Keys.DAYDREAM_RISK, riskWord(box.card().risk()));
                int riskW = this.font.width(risk);
                Nb.text(g, this.font, risk, x + inner - riskW, y, riskColor(theme, box.card().risk()));
                String name = Nb.clip(this.font, row.text(), inner - riskW - 6);
                Nb.text(g, this.font, name, x, y, theme.accent());
            } else {
                Nb.text(g, this.font, row.text(), x, y, toneColor(theme, row.tone()));
            }
            y += lineH();
            first = false;
        }
        boolean live = !busy;
        drawButton(g, theme, box.accept(), I18n.get(Keys.DAYDREAM_DO), true,
                live && box.accept().hit(mouseX, mouseY), live);
        drawButton(g, theme, box.reject(), I18n.get(Keys.DAYDREAM_DISCARD), false,
                live && box.reject().hit(mouseX, mouseY), live);
    }

    private void drawButton(GuiGraphics g, UiTheme theme, Rect rect, String label,
                            boolean primary, boolean hovered, boolean enabled) {
        int fill;
        int border;
        if (primary) {
            fill = enabled ? theme.cta() : UiTheme.mix(theme.cta(), theme.band(), 0.55f);
            if (hovered) {
                fill = BuddyStyle.hoverBrighten(fill);
            }
            border = fill;
        } else {
            fill = hovered ? theme.over() : theme.surface();
            if (!enabled) {
                fill = UiTheme.mix(fill, theme.band(), 0.5f);
            }
            border = theme.surfaceBorder();
        }
        BuddyStyle.box(new McDrawSurface(g, this.font), rect.x(), rect.y(), rect.w(), rect.h(), fill, border);
        String shown = Nb.clip(this.font, label, rect.w() - 8);
        int tx = rect.x() + (rect.w() - this.font.width(shown)) / 2;
        int ty = rect.y() + (rect.h() - this.font.lineHeight) / 2 + 1;
        int color = primary ? theme.onCta() : theme.onBand();
        if (!enabled) {
            color = theme.onBandFaint();
        }
        Nb.text(g, this.font, shown, tx, ty, color);
    }

    private static int toneColor(UiTheme theme, Tone tone) {
        return switch (tone) {
            case NAME -> theme.accent();
            case TITLE -> theme.text();
            case WHY -> theme.onBand();
            case EVIDENCE -> theme.onBandFaint();
            case SKETCH -> theme.faint();
        };
    }

    private static String riskWord(String risk) {
        String value = risk == null ? "" : risk.toLowerCase(Locale.ROOT);
        return switch (value) {
            case "safe" -> I18n.get(Keys.DAYDREAM_RISK_SAFE);
            case "ask" -> I18n.get(Keys.DAYDREAM_RISK_ASK);
            case "never" -> I18n.get(Keys.DAYDREAM_RISK_NEVER);
            default -> risk == null || risk.isBlank() ? "?" : risk;
        };
    }

    private static int riskColor(UiTheme theme, String risk) {
        return switch (risk == null ? "" : risk.toLowerCase(Locale.ROOT)) {
            case "safe" -> theme.ok();
            case "ask" -> theme.run();
            case "never" -> theme.fail();
            default -> theme.textDim();
        };
    }

    // ---- 交互 ----

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && !busy) {
            clampScroll();
            if (mouseY >= contentTop() && mouseY <= contentBottom()) {
                for (Box box : layoutCards()) {
                    if (box.accept().hit(mouseX, mouseY)) {
                        act(box.card(), true);
                        return true;
                    }
                    if (box.reject().hit(mouseX, mouseY)) {
                        act(box.card(), false);
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void act(DaydreamCards.Card card, boolean accept) {
        busy = true;
        error = null;
        Runnable done = () -> {
            cards.remove(card);
            DaydreamCards.refreshAsync(null);
            if (cards.isEmpty()) {
                onClose();
                return;
            }
            busy = false;
            clampScroll();
        };
        Consumer<String> failed = message -> {
            busy = false;
            error = I18n.get(Keys.DAYDREAM_FAILED, message);
            errorAt = System.currentTimeMillis();
        };
        if (accept) {
            DaydreamCards.accept(card, done, failed);
        } else {
            DaydreamCards.reject(card, done, failed);
        }
    }

    private void scrollBy(double delta) {
        scroll = Math.max(0, Math.min(scroll + delta, maxScroll()));
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            scrollBy(-scrollY * 12);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_UP) {
            scrollBy(-lineH() * 2);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_DOWN) {
            scrollBy(lineH() * 2);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
