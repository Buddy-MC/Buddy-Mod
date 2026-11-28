package com.buddymc.buddy.api.client.hud;

import com.buddymc.buddy.api.client.agent.BuddyRoster;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.client.player.AbstractClientPlayer;

import java.util.List;
import java.util.UUID;

/**
 * Console-like HUD while the camera is inside a companion.
 *
 * <p>The external brain already streams its thinking/reply text into the head
 * bubble ({@code buddy_bubble} → {@code SpeechBubbles.externalBubble}). While
 * spectating that companion we reuse the same text here, in a larger panel,
 * instead of duplicating the whole Brain event pipeline. No extra network
 * traffic, no per-token MSP calls.
 */
public final class CompanionConsoleHud {
    private static final int MAX_LINES = 12;
    private static final int LINE_H = 10;

    private CompanionConsoleHud() {}

    public static void render(GuiGraphics g) {
        com.buddymc.buddy.api.client.ui.SafeUi.run("companion-console",
                () -> renderInner(g));
    }

    private static void renderInner(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.options.hideGui) return;
        Entity camera = mc.getCameraEntity();
        if (!(camera instanceof AbstractClientPlayer body) || body == mc.player) return;

        UUID id = body.getUUID();
        String name = BuddyRoster.instance().name(id);
        if (name == null) return;
        SpeechBubbles.View view = SpeechBubbles.view(id);
        String text = view != null && view.hasText() ? view.text() : "";
        boolean busy = view != null && view.hasStatus();
        if (text.isBlank() && !busy) return;

        Font font = mc.font;
        int w = Math.min(480, g.guiWidth() - 24);
        List<FormattedCharSequence> lines = text.isBlank()
                ? List.of()
                : font.split(Component.literal(text), w - 16);
        if (lines.size() > MAX_LINES) {
            lines = lines.subList(lines.size() - MAX_LINES, lines.size());
        }
        int h = 24 + lines.size() * LINE_H + (busy ? 13 : 0);
        int x = 12;
        int y = g.guiHeight() - h - 12;

        g.fill(x, y, x + w, y + h, 0xD9101820);
        g.fill(x, y, x + w, y + 2, 0xFF36D6D0);
        g.drawString(font, "控制台 · " + name, x + 8, y + 7, 0xFF9FD3E6, false);
        int ty = y + 22;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, x + 8, ty, 0xFFE8F4FF, false);
            ty += LINE_H;
        }
        if (busy) {
            String status = view.activity() != null
                    ? "执行中 · " + view.activity()
                    : (view.asking() ? "等你点头" : "思考中");
            g.drawString(font, "> " + status, x + 8, ty + 2, 0xFFFFC862, false);
        }
    }
}
