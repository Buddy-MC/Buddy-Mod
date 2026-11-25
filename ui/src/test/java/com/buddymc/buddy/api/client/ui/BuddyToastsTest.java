package com.buddymc.buddy.api.client.ui;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * toast 状态机的时序契约(时间全注入,零真实时钟):滑入→停留→滑出→下一条、
 * 排版只发生一次、ERROR 停留下限、滑动期位移在屏内外之间。
 */
class BuddyToastsTest {

    /** 假画布:记录每帧的绘制与测量,是断言的观察窗。 */
    private static final class FakeSurface implements IDrawSurface {
        int widthCalls;
        final List<int[]> rects = new ArrayList<>();
        final List<String> texts = new ArrayList<>();

        @Override public void fillRect(int x, int y, int w, int h, int argb) {
            rects.add(new int[]{x, y, w, h});
        }
        @Override public void drawText(String t, int x, int y, int argb, boolean shadow) {
            texts.add(t);
        }
        @Override public int textWidth(String t) { widthCalls++; return t.length() * 6; }
        @Override public int lineHeight() { return 10; }
        @Override public void pushScissor(int x, int y, int w, int h) {}
        @Override public void popScissor() {}

        void resetFrame() { rects.clear(); texts.clear(); }
    }

    private static final BuddyTheme.Colors C = BuddyTheme.DARK.colors();
    private static final int SCREEN_W = 320;

    @Test
    void lifecycleSlideInVisibleSlideOutThenNext() {
        BuddyToasts toasts = new BuddyToasts();
        FakeSurface s = new FakeSurface();
        toasts.push(BuddyToasts.Severity.INFO, "first");
        toasts.push(BuddyToasts.Severity.INFO, "second");

        // 状态从进入时刻起算满时长(跳表不快进)——按级联时刻逐帧推进。
        // 入场首帧 alpha=0 不画文字(渐显),文字断言放在停留期。
        toasts.render(s, SCREEN_W, 0, C, 0);                       // 滑入首帧
        long tVisible = BuddyToasts.SLIDE_MS + 1;
        s.resetFrame();
        toasts.render(s, SCREEN_W, 0, C, tVisible);                 // 进入停留(计时起点 tVisible)
        assertEquals("first", s.texts.get(0));

        long tSlideOut = tVisible + BuddyToasts.VISIBLE_MAX_MS + 1;
        toasts.render(s, SCREEN_W, 0, C, tSlideOut);                // 进入滑出(计时起点 tSlideOut)
        toasts.render(s, SCREEN_W, 0, C, tSlideOut + BuddyToasts.SLIDE_MS + 1); // 滑出完成,current 清空
        long tSecond = tSlideOut + BuddyToasts.SLIDE_MS + 2;
        toasts.render(s, SCREEN_W, 0, C, tSecond);                  // 下一条滑入首帧
        s.resetFrame();
        toasts.render(s, SCREEN_W, 0, C, tSecond + BuddyToasts.SLIDE_MS + 1);   // 下一条停留
        assertEquals("second", s.texts.get(0));
    }

    @Test
    void layoutHappensExactlyOnce() {
        BuddyToasts toasts = new BuddyToasts();
        FakeSurface s = new FakeSurface();
        toasts.push(BuddyToasts.Severity.INFO, "一条会折行的比较长的通知文本内容");
        toasts.render(s, SCREEN_W, 0, C, 0);
        int callsAfterFirstFrame = s.widthCalls;
        assertTrue(callsAfterFirstFrame > 0);
        for (int frame = 1; frame <= 50; frame++) {
            toasts.render(s, SCREEN_W, 0, C, frame * 16L);
        }
        assertEquals(callsAfterFirstFrame, s.widthCalls, "渲染帧内发生了重新排版");
    }

    @Test
    void visibleToastSitsInsideScreenSlidingStartsOutside() {
        BuddyToasts toasts = new BuddyToasts();
        FakeSurface s = new FakeSurface();
        toasts.push(BuddyToasts.Severity.INFO, "hi");

        toasts.render(s, SCREEN_W, 0, C, 0);                        // t=0 完全收起
        int[] first = s.rects.get(0);
        assertTrue(first[0] >= SCREEN_W - BuddyToasts.MARGIN, "滑入起点应在屏幕右缘外");

        s.resetFrame();
        toasts.render(s, SCREEN_W, 0, C, BuddyToasts.SLIDE_MS + 10); // 停留期
        int[] settled = s.rects.get(0);
        assertEquals(SCREEN_W - BuddyToasts.MARGIN - settled[2], settled[0], "停留期应贴右缘且全部在屏内");
    }

    @Test
    void aToastLinesUpBelowTheGivenTop() {
        BuddyToasts toasts = new BuddyToasts();
        FakeSurface s = new FakeSurface();
        toasts.push(BuddyToasts.Severity.INFO, "hi");

        toasts.render(s, SCREEN_W, 64, C, BuddyToasts.SLIDE_MS + 10);
        assertEquals(64 + BuddyToasts.MARGIN, s.rects.get(0)[1], "右上角已有别人的通知时,排到它们下面");
    }

    @Test
    void errorStaysLongerThanShortInfo() {
        BuddyToasts info = new BuddyToasts();
        BuddyToasts error = new BuddyToasts();
        FakeSurface s = new FakeSurface();
        info.push(BuddyToasts.Severity.INFO, "ok");
        error.push(BuddyToasts.Severity.ERROR, "ok");
        info.render(s, SCREEN_W, 0, C, 0);
        error.render(s, SCREEN_W, 0, C, 0);

        long probe = BuddyToasts.SLIDE_MS + BuddyToasts.VISIBLE_MIN_MS + BuddyToasts.PER_CHAR_MS * 2 + 100;
        // INFO 在 probe 时刻已进入滑出乃至结束;ERROR 因停留下限仍在停留期。
        for (long t = 100; t <= probe; t += 100) {
            s.resetFrame();
            info.render(s, SCREEN_W, 0, C, t);
            error.render(s, SCREEN_W, 0, C, t);
        }
        s.resetFrame();
        error.render(s, SCREEN_W, 0, C, probe);
        assertEquals(1, s.texts.size(), "ERROR 应仍在展示");
    }

    @Test
    void theDisplayTimeScaleStretchesTheStay() {
        BuddyToasts plain = new BuddyToasts();
        BuddyToasts slow = new BuddyToasts(() -> 2.0);
        FakeSurface s = new FakeSurface();
        plain.push(BuddyToasts.Severity.INFO, "ok");
        slow.push(BuddyToasts.Severity.INFO, "ok");
        plain.render(s, SCREEN_W, 0, C, 0);
        slow.render(s, SCREEN_W, 0, C, 0);

        long stay = BuddyToasts.VISIBLE_MIN_MS + BuddyToasts.PER_CHAR_MS * 2;
        long probe = BuddyToasts.SLIDE_MS + stay + BuddyToasts.SLIDE_MS + 100;
        for (long t = 100; t <= probe; t += 100) {
            s.resetFrame();
            plain.render(s, SCREEN_W, 0, C, t);
            slow.render(s, SCREEN_W, 0, C, t);
        }
        assertTrue(plain.isIdle(), "不缩放的那条已经走完");
        s.resetFrame();
        slow.render(s, SCREEN_W, 0, C, probe);
        assertEquals(1, s.texts.size(), "倍数 2 的那条还在停留——原版'通知显示时间'调长,我们的也跟着长");
    }

    @Test
    void pushIsSafeBeforeAnyRenderAndQueueDrainsToIdle() {
        BuddyToasts toasts = new BuddyToasts();
        toasts.push(BuddyToasts.Severity.WARN, "w");
        assertTrue(!toasts.isIdle());
        FakeSurface s = new FakeSurface();
        long t = 0;
        for (int i = 0; i < 500 && !toasts.isIdle(); i++) {
            toasts.render(s, SCREEN_W, 0, C, t += 100);
        }
        assertTrue(toasts.isIdle(), "队列应最终排空");
    }
}
