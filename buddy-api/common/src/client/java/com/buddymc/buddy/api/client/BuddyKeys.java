package com.buddymc.buddy.api.client;

import net.minecraft.client.resources.language.I18n;
import com.buddymc.buddy.api.data.ModLanguageData.Keys;
import com.buddymc.buddy.api.agent.conversation.Conversation;
import com.buddymc.buddy.api.client.agent.Conversations;
import com.buddymc.buddy.api.client.agent.BuddyRoster;
import com.buddymc.buddy.api.client.chat.CompanionChatScreen;
import com.buddymc.buddy.api.client.chat.CompanionWheelScreen;
import com.buddymc.buddy.api.client.chat.QuickVoice;
import com.buddymc.buddy.api.client.chat.SelectedCompanion;
import com.buddymc.buddy.api.client.screen.BuddyScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * Shared key mappings: defined once here, registered by each loader's client
 * init (Fabric {@code KeyMappingHelper} / NeoForge {@code RegisterKeyMappingsEvent}),
 * polled once per client tick via {@link #tick()}.
 *
 * <p>快捷交互三件套围绕「当前交互对象」({@link SelectedCompanion}):
 * 轮盘选人 → 对话键发文字 → 语音键按住说话。默认键位都避开原版占用,
 * Controls 的 Buddy 区可随意改绑。
 */
public final class BuddyKeys {

    /** Dedicated vanilla Controls category so the binding is easy to find and rebind (Options → Controls → Buddy). */
    public static final String CATEGORY = com.buddymc.buddy.api.data.ModLanguageData.Keys.KEY_CATEGORY_BUDDY;

    /** G — open the companion roster panel (or straight into chat with a single pet). */
    public static final KeyMapping OPEN_ROSTER = new KeyMapping(
            com.buddymc.buddy.api.data.ModLanguageData.Keys.KEY_OPEN_ROSTER,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G,
            CATEGORY);

    /** R(按住)— 同伴轮盘:滚轮/指向选中当前交互对象,松开确认。 */
    public static final KeyMapping COMPANION_WHEEL = new KeyMapping(
            com.buddymc.buddy.api.data.ModLanguageData.Keys.KEY_COMPANION_WHEEL,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R,
            CATEGORY);

    /** Y — 快捷对话:对当前交互对象弹极简输入框(准星指着谁则优先谁)。 */
    public static final KeyMapping TALK_COMPANION = new KeyMapping(
            com.buddymc.buddy.api.data.ModLanguageData.Keys.KEY_TALK_COMPANION,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y,
            CATEGORY);

    /** V(按住)— 快捷语音:对讲机式,松开把转写发给当前交互对象。 */
    public static final KeyMapping QUICK_VOICE = new KeyMapping(
            com.buddymc.buddy.api.data.ModLanguageData.Keys.KEY_QUICK_VOICE,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V,
            CATEGORY);

    /** L — 旁观模式轮换同伴视角；Shift+L 回到自己。 */
    public static final KeyMapping SPECTATE_CYCLE = new KeyMapping(
            com.buddymc.buddy.api.data.ModLanguageData.Keys.KEY_SPECTATE_CYCLE,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M,
            CATEGORY);

    private static boolean voiceWasDown;

    private BuddyKeys() {}

    /** Per-client-tick poll; key presses only register while no screen is open. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        while (OPEN_ROSTER.consumeClick()) {
            if (mc.player != null && mc.screen == null) {
                BuddyScreen.openWorkspace();
            }
        }
        while (COMPANION_WHEEL.consumeClick()) {
            if (mc.player == null || mc.screen != null) {
                continue;
            }
            if (BuddyRoster.instance().entries().isEmpty()) {
                com.buddymc.buddy.api.client.hud.TalkHint.flash(I18n.get(Keys.KEYS_NO_COMPANION), 3000);
                continue;
            }
            mc.setScreen(new CompanionWheelScreen());
        }
        while (TALK_COMPANION.consumeClick()) {
            if (mc.player == null || mc.screen != null) {
                continue;
            }
            // 有征询挂着先答征询:对象是最早在等的那位,不看准星——右上角弹出来说按这个键答的就是她
            var asking = com.buddymc.buddy.api.client.consent.ConsentCards.first();
            if (asking != null) {
                mc.setScreen(new CompanionChatScreen(Conversations.instance().of(asking.companion())));
                continue;
            }
            // 没有征询再看白日梦:有 pending 开卡片,没有/Runtime 不在就退回普通聊天
            com.buddymc.buddy.api.client.daydream.DaydreamCards.openIfPending(() -> openTalk(mc));
        }
        while (SPECTATE_CYCLE.consumeClick()) {
            if (mc.player == null || mc.screen != null) {
                continue;
            }
            if (mc.player.isSpectator() && mc.player.isShiftKeyDown()) {
                com.buddymc.buddy.api.client.chat.SpectateCycle.backToSelf();
            } else {
                com.buddymc.buddy.api.client.chat.SpectateCycle.next();
            }
        }
        // 快捷语音:按下沿开录,抬起沿(或任何界面弹开)收音发送
        boolean voiceDown = QUICK_VOICE.isDown() && mc.player != null && mc.screen == null;
        if (voiceDown && !voiceWasDown) {
            QuickVoice.press();
        } else if (!voiceDown && voiceWasDown) {
            QuickVoice.release();
        }
        voiceWasDown = voiceDown;
        com.buddymc.buddy.api.client.skin.AutoSkins.tick();
    }

    /** Y 的最后一站:对当前交互对象开极简聊天;没选中就提示先选人。 */
    private static void openTalk(Minecraft mc) {
        if (mc.player == null || mc.screen != null) {
            return;
        }
        Conversation target = SelectedCompanion.resolveTarget();
        if (target == null) {
            com.buddymc.buddy.api.client.hud.TalkHint.flash(I18n.get(Keys.KEYS_PICK_FIRST,
                    COMPANION_WHEEL.getTranslatedKeyMessage().getString()), 3000);
            return;
        }
        mc.setScreen(new CompanionChatScreen(target));
    }
}
