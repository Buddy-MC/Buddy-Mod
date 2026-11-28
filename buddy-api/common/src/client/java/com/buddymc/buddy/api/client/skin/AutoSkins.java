package com.buddymc.buddy.api.client.skin;

import com.buddymc.buddy.api.Constants;
import com.buddymc.buddy.api.client.agent.BuddyRoster;
import com.buddymc.buddy.api.client.agent.ClientCompanions;
import com.buddymc.buddy.api.skin.SkinRef;
import com.buddymc.buddy.api.skin.SkinSigning;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One-shot wardrobe for the four named companions in the demo world.
 *
 * <p>The skin files live in {@code config/buddy/skins}; this only wears them
 * once per name per session. It is deliberately a client convenience: signing
 * still goes through the normal wardrobe/MineSkin queue, and the server still
 * validates the signature.
 */
public final class AutoSkins {
    private static final Map<String, String> WANTED = Map.of(
            "大肥鱼", "deepseek",
            "克劳德", "claude",
            "GPT", "chatgpt",
            "哈基米", "gemini");
    private static final Set<String> ATTEMPTED = ConcurrentHashMap.newKeySet();
    private static long nextCheck;

    private AutoSkins() {}

    /** Client tick; cheap no-op until a roster and local skin files exist. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) return;
        long now = System.currentTimeMillis();
        if (now < nextCheck) return;
        nextCheck = now + 1500;

        var roster = BuddyRoster.instance().entries();
        if (roster.isEmpty()) return;
        List<SkinChoices.Choice> choices = SkinChoices.mine();
        if (choices.isEmpty()) return;

        for (BuddyRoster.Entry entry : roster) {
            String wanted = WANTED.get(entry.name());
            if (wanted == null || ATTEMPTED.contains(entry.name())) continue;
            SkinChoices.Choice choice = null;
            for (SkinChoices.Choice c : choices) {
                if (c.name().equals(wanted) && c.usable()) {
                    choice = c;
                    break;
                }
            }
            if (choice == null) continue;
            ATTEMPTED.add(entry.name());

            SkinRef ref = choice.ref(choice.variant());
            SkinRef worn = SkinRef.parse(ClientCompanions.getOrCreate(entry.uuid()).skinId());
            if (worn != null && worn.hash().equals(ref.hash())) continue;
            try {
                long ticket = ClientSkins.wear(entry.uuid(), choice, choice.variant(),
                        new SkinSigning.Listener() {
                            @Override
                            public void done(SkinSigning.Outcome outcome) {
                                if (!outcome.ok()) {
                                    Constants.LOG.warn("[buddy-skin] auto skin for {} failed: {}",
                                            entry.name(), outcome.problem().getMessage());
                                }
                            }
                        });
                Constants.LOG.info("[buddy-skin] auto skin for {}: {}", entry.name(), ticket);
            } catch (RuntimeException failed) {
                Constants.LOG.warn("[buddy-skin] auto skin for {} rejected: {}",
                        entry.name(), failed.getMessage());
            }
        }
    }
}
