package com.buddymc.buddy.api.plugin;

import com.buddymc.buddy.api.CompanionEvent;
import com.buddymc.buddy.api.BuddyApi;
import com.buddymc.buddy.api.BuddyPlugin;
import com.buddymc.buddy.api.BuddyPlugins;
import com.buddymc.buddy.api.agent.scope.Scope;
import com.buddymc.buddy.api.plugin.PluginRoster.Kind;
import com.buddymc.buddy.api.plugin.PluginRoster.Meta;
import com.buddymc.buddy.api.plugin.PluginRoster.Source;
import com.buddymc.buddy.api.plugin.PluginRoster.Status;
import com.buddymc.buddy.api.plugin.PluginRoster.Unloading;
import com.buddymc.buddy.api.store.Io;
import com.buddymc.buddy.api.store.JsonDoc;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 插件花名册:每个插件留一行(联动的目标没装也在),停用名单决定装不装、开关当场装上或撤回它的登记(声明了卸下要重启的除外),
 * 装的时候记下它加了什么,装不上的原因照实记。
 */
class PluginRosterTest {

    private static final Function<Scope, BuddyApi> DOOR = PluginRosterFixture.INERT_DOORS;

    /**
     * 只往作用域里记一笔的门:一次 {@code on} 是一条登记,撤回时把计数减回去——验花名册的开关与撤回,登记表本身另有各自的测试。
     */
    private static Function<Scope, BuddyApi> counting(AtomicInteger registered) {
        return scope -> (BuddyApi) Proxy.newProxyInstance(PluginRosterTest.class.getClassLoader(),
                new Class<?>[] {BuddyApi.class}, (proxy, method, args) -> {
                    if (method.getName().equals("on")) {
                        registered.incrementAndGet();
                        scope.add(registered::decrementAndGet);
                    }
                    return null;
                });
    }

    private static PluginSwitches switches(Path dir) {
        return new PluginSwitches(new JsonDoc(dir.resolve("plugins.json"), JsonDoc.Format.of(1), Io.direct(e -> {
            throw e;
        })));
    }

    private static PluginRoster roster(Path dir) {
        return new PluginRoster(() -> switches(dir), id -> Meta.NONE);
    }

    private static PluginRoster.Plugin row(PluginRoster roster, String id) {
        return roster.plugins().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void aLinkIsListedWithItsTargetAndSource(@TempDir Path dir) {
        PluginRoster roster = roster(dir);

        assertTrue(roster.admit(Source.BUNDLED, "ysm", "yes_steve_model"));

        PluginRoster.Plugin link = row(roster, "ysm");
        assertEquals("yes_steve_model", link.target());
        assertEquals(Source.BUNDLED, link.source());
        assertEquals(Status.LOADED, link.status());
    }

    /** 名单上写着一个这台服务器没装目标的联动:那一行留在文件里不动,装回目标模组后照样生效。 */
    @Test
    void anEntryForALinkWhoseTargetIsAbsentStaysInTheFile(@TempDir Path dir) {
        switches(dir).write(java.util.Set.of("tlm"));
        PluginRoster roster = roster(dir);
        roster.run("other", buddy -> { }, Unloading.LIVE, DOOR);
        assertNull(roster.setDisabled("other", true));

        assertTrue(roster.plugins().stream().noneMatch(p -> p.id().equals("tlm")));
        assertEquals(java.util.Set.of("tlm", "other"), switches(dir).disabled());
    }

    @Test
    void aPluginOnTheListAtStartIsNotSetUpUntilItIsSwitchedOn(@TempDir Path dir) {
        switches(dir).write(java.util.Set.of("off"));
        PluginRoster roster = roster(dir);
        AtomicInteger registered = new AtomicInteger();
        AtomicInteger ran = new AtomicInteger();
        BuddyPlugin plugin = buddy -> {
            ran.incrementAndGet();
            buddy.on(CompanionEvent.SPAWN, body -> { });
        };

        roster.run("off", plugin, Unloading.LIVE, counting(registered));
        roster.run("on", plugin, Unloading.LIVE, counting(registered));

        assertEquals(1, ran.get(), "名单上的 setup 不跑");
        assertEquals(1, registered.get());
        assertEquals(Status.DISABLED, row(roster, "off").status());
        assertEquals(Status.LOADED, row(roster, "on").status());
        assertTrue(row(roster, "off").disabled());
        assertFalse(row(roster, "off").pending(), "设定和状态一致");

        assertNull(roster.setDisabled("off", false));
        assertEquals(2, ran.get(), "开关一翻,登记当场装上");
        assertEquals(Status.LOADED, row(roster, "off").status());
        assertEquals(2, registered.get());

        assertNull(roster.setDisabled("on", true));
        assertEquals(1, registered.get(), "关掉的那个插件登记的一切当场撤回");
        assertEquals(Status.DISABLED, row(roster, "on").status());
        assertEquals(Map.of(), row(roster, "on").adds());
        assertFalse(row(roster, "on").pending());
        assertEquals(java.util.Set.of("on"), switches(dir).disabled(), "改动落了盘");
    }

    /**
     * 启动时名单上的插件不 setup、状态是已关闭,没在名单上的照常装:换一份预先写好名单的新花名册,经真的那扇门
     * ({@link BuddyPlugins#register})装两个插件,看它们登记的事件种类在不在,花名册里各是哪一行、加了什么。
     */
    @Test
    void aPluginOnTheListAtStartIsNotSetUpThroughTheRealDoor(@TempDir Path dir) {
        switches(dir).write(java.util.Set.of("gt_start_off"));
        PluginRoster roster = roster(dir);
        PluginRoster before = BuddyPlugins.roster();
        BuddyPlugins.useRoster(roster);
        try {
            BuddyPlugins.register("gt_start_off", buddy -> buddy.registerEventType("gametest_start_off", false));
            BuddyPlugins.register("gt_start_on", buddy -> buddy.registerEventType("gametest_start_on", false));
        } finally {
            BuddyPlugins.useRoster(before);
        }

        assertFalse(com.buddymc.buddy.api.agent.inbox.EventTypes.isRegistered("gametest_start_off"), "名单上的插件被装上了");
        assertTrue(com.buddymc.buddy.api.agent.inbox.EventTypes.isRegistered("gametest_start_on"), "不在名单上的插件没装");
        assertEquals(Status.DISABLED, row(roster, "gt_start_off").status());
        assertEquals(Status.LOADED, row(roster, "gt_start_on").status());
        assertEquals(1, row(roster, "gt_start_on").adds().get(Kind.EVENT_TYPE), "装上的插件没记下它加了什么");
    }

    /** 关了再开:setup 再跑一遍,登记回来,记数从头记。 */
    @Test
    void switchingOffAndOnAgainRegistersItAgain(@TempDir Path dir) {
        PluginRoster roster = roster(dir);
        AtomicInteger registered = new AtomicInteger();
        roster.run("p", buddy -> buddy.on(CompanionEvent.SPAWN, body -> { }), Unloading.LIVE, counting(registered));

        assertNull(roster.setDisabled("p", true));
        assertEquals(0, registered.get());
        assertNull(roster.setDisabled("p", false));
        assertEquals(1, registered.get());
        assertEquals(Map.of(Kind.EVENT_LISTENER, 1), row(roster, "p").adds());
    }

    /** 声明了卸下要重启的插件:关它登记照旧留着,界面标重启后生效;翻回来就对得上了。 */
    @Test
    void aPluginThatNeedsARestartToUnloadStaysUntilThen(@TempDir Path dir) {
        PluginRoster roster = roster(dir);
        AtomicInteger registered = new AtomicInteger();
        roster.run("loader", buddy -> buddy.on(CompanionEvent.SPAWN, body -> { }), Unloading.NEEDS_RESTART,
                counting(registered));

        assertNull(roster.setDisabled("loader", true));
        assertEquals(1, registered.get());
        assertEquals(Status.LOADED, row(roster, "loader").status());
        assertTrue(row(roster, "loader").disabled());
        assertTrue(row(roster, "loader").pending());
        assertThrows(IllegalStateException.class, () -> roster.withdraw("loader"));
        assertThrows(IllegalStateException.class, () -> roster.reload("loader"));

        assertNull(roster.setDisabled("loader", false));
        assertFalse(row(roster, "loader").pending());
    }

    /** 启动时在名单上、登记方没把 setup 交来(只报了到):翻到开装不上,标重启后生效。 */
    @Test
    void aPluginThatWasNeverSetUpNeedsARestartToSwitchOn(@TempDir Path dir) {
        switches(dir).write(java.util.Set.of("late"));
        PluginRoster roster = roster(dir);
        assertFalse(roster.admit(Source.BUNDLED, "late", "some_mod"));

        assertNull(roster.setDisabled("late", false));

        assertEquals(Status.DISABLED, row(roster, "late").status());
        assertTrue(row(roster, "late").pending());
    }

    /** 重登 = 撤回 + setup 再跑;撤回 = 登记与花名册的行都没了;两样都发"登记变了"。 */
    @Test
    void reloadRunsTheSetupAgainAndWithdrawRemovesTheRow(@TempDir Path dir) {
        PluginRoster roster = roster(dir);
        AtomicInteger registered = new AtomicInteger();
        AtomicInteger changed = new AtomicInteger();
        var listening = Registrations.onChanged(changed::incrementAndGet);
        try {
            roster.run("p", buddy -> buddy.on(CompanionEvent.SPAWN, body -> { }), Unloading.LIVE, counting(registered));
            int afterRun = changed.get();

            roster.reload("p");
            assertEquals(1, registered.get(), "撤了旧的、装了新的,不是叠上去");
            assertTrue(changed.get() > afterRun, "重登发了登记变了");

            int afterReload = changed.get();
            roster.withdraw("p");
            assertEquals(0, registered.get());
            assertTrue(changed.get() > afterReload);
            assertTrue(roster.plugins().stream().noneMatch(p -> p.id().equals("p")));
            assertThrows(IllegalArgumentException.class, () -> roster.withdraw("p"));
        } finally {
            listening.close();
        }
    }

    /** 装上时 setup 抛了:这个插件登记了一半的也撤回,不留半截;开关翻了、状态是失败、原因交回。 */
    @Test
    void aSetupThatThrowsWhenSwitchedOnLeavesNothingBehind(@TempDir Path dir) {
        switches(dir).write(java.util.Set.of("shaky"));
        PluginRoster roster = roster(dir);
        AtomicInteger registered = new AtomicInteger();
        roster.run("shaky", buddy -> {
            buddy.on(CompanionEvent.SPAWN, body -> { });
            throw new IllegalStateException("没有 Foo");
        }, Unloading.LIVE, counting(registered));

        String problem = roster.setDisabled("shaky", false);

        assertTrue(problem.contains("没有 Foo"), problem);
        assertEquals(0, registered.get());
        assertEquals(Status.FAILED, row(roster, "shaky").status());
    }

    @Test
    void theNextStartReadsWhatWasWritten(@TempDir Path dir) {
        PluginRoster first = roster(dir);
        first.admit(Source.JAR, "probe", "");
        assertNull(first.setDisabled("probe", true));

        PluginRoster second = roster(dir);
        AtomicInteger ran = new AtomicInteger();
        second.run("probe", buddy -> ran.incrementAndGet(), Unloading.LIVE, DOOR);

        assertEquals(0, ran.get());
        assertEquals(Status.DISABLED, row(second, "probe").status());
    }

    /** Buddy 的内容也是插件之一:在启动名单上就不装,和别的插件一样用开关管。 */
    @Test
    void buddyIsAPluginLikeAnyOtherAndCanBeSwitchedOff(@TempDir Path dir) {
        switches(dir).write(java.util.Set.of(BuddyPlugins.BUDDY));
        PluginRoster roster = roster(dir);

        assertFalse(roster.admit(Source.BUNDLED, BuddyPlugins.BUDDY, ""));

        assertEquals(Status.DISABLED, row(roster, BuddyPlugins.BUDDY).status());
        assertNull(roster.setDisabled(BuddyPlugins.BUDDY, false));
        assertTrue(row(roster, BuddyPlugins.BUDDY).pending(), "它的内容没装上过,开起来要重启");
        assertNotNull(roster.setDisabled("nobody", true), "没登记过的插件没有开关");
    }

    @Test
    void aSetupThatThrowsIsRecordedWithItsReasonAndRethrown(@TempDir Path dir) {
        PluginRoster roster = roster(dir);

        IllegalStateException thrown = assertThrows(IllegalStateException.class, () ->
                roster.run("broken", buddy -> {
                    throw new IllegalStateException("没有 Foo");
                }, Unloading.LIVE, DOOR));

        assertEquals("没有 Foo", thrown.getMessage());
        PluginRoster.Plugin row = row(roster, "broken");
        assertEquals(Status.FAILED, row.status());
        assertTrue(row.reason().contains("没有 Foo"), row.reason());
    }

    @Test
    void whatAPluginAddsIsCountedFromWhatItRegistered(@TempDir Path dir) throws IOException {
        Path buddyDir = dir.resolve("buddy");
        Files.createDirectories(buddyDir.resolve("skills").resolve("p").resolve("a"));
        Files.createDirectories(buddyDir.resolve("skills").resolve("p").resolve("b"));
        Files.writeString(buddyDir.resolve("skills").resolve("p").resolve("a").resolve("SKILL.md"), "x");
        Files.writeString(buddyDir.resolve("skills").resolve("p").resolve("b").resolve("SKILL.md"), "x");
        Files.createDirectories(buddyDir.resolve("modules").resolve("p"));
        Files.writeString(buddyDir.resolve("modules").resolve("p").resolve("g.lua"), "return {}");
        PluginRoster roster = roster(dir);

        roster.run("p", buddy -> {
            buddy.on(CompanionEvent.SPAWN, body -> { });
            buddy.on(CompanionEvent.REMOVE, body -> { });
            buddy.api("one", "x", Object.class);
            buddy.api("two", "x", Object.class);
            buddy.command(LiteralArgumentBuilder.literal("verb"));
            buddy.registerEventType("p_event", false);
            buddy.bundleContent(buddyDir);
        }, Unloading.LIVE, DOOR);

        assertEquals(Map.of(Kind.EVENT_LISTENER, 2, Kind.API_GROUP, 2, Kind.COMMAND, 1, Kind.EVENT_TYPE, 1,
                Kind.SKILL, 2, Kind.MODULE, 1), row(roster, "p").adds());
    }

    @Test
    void oneIdRegisteredSeveralTimesIsOneRowThatAddsUp(@TempDir Path dir) {
        PluginRoster roster = roster(dir);

        roster.run("same", buddy -> buddy.api("a", "x", Object.class), Unloading.LIVE, DOOR);
        roster.run("same", buddy -> buddy.api("b", "x", Object.class), Unloading.LIVE, DOOR);

        assertEquals(1, roster.plugins().size());
        assertEquals(2, row(roster, "same").adds().get(Kind.API_GROUP));
    }

    @Test
    void anEmbeddedLinkIsNamedAfterItsTargetAndCarriesBuddysVersion(@TempDir Path dir) {
        Map<String, Meta> mods = Map.of(
                BuddyPlugins.BUDDY, new Meta("Buddy", "1.2.3", List.of("Buddy-MC")),
                "touhou_little_maid", new Meta("Touhou Little Maid", "9", List.of("TartaricAcid")),
                "standalone", new Meta("Stand Alone", "0.5", List.of("someone")));
        PluginRoster roster = new PluginRoster(() -> switches(dir), id -> mods.getOrDefault(id, Meta.NONE));

        roster.admit(Source.BUNDLED, "tlm", "touhou_little_maid");
        roster.run("standalone", buddy -> { }, Unloading.LIVE, DOOR);
        roster.run("anonymous", buddy -> { }, Unloading.LIVE, DOOR);

        PluginRoster.Plugin link = row(roster, "tlm");
        assertEquals("Touhou Little Maid", link.name());
        assertEquals("1.2.3", link.version());
        assertEquals(List.of("Buddy-MC"), link.authors());
        PluginRoster.Plugin jar = row(roster, "standalone");
        assertEquals("Stand Alone", jar.name());
        assertEquals("0.5", jar.version());
        assertEquals("anonymous", row(roster, "anonymous").name(), "加载器不认识它,就用 id");
    }

    /** 一个来源的 id 不能被另一种来源往里加东西:脚本不能给 tlm 添登记。 */
    @Test
    void aScriptCannotAddToAPluginOfAnotherSource(@TempDir Path dir) {
        PluginRoster roster = roster(dir);
        roster.run("tlm", buddy -> { }, Unloading.LIVE, DOOR);

        assertThrows(IllegalArgumentException.class, () -> roster.admit(Source.SCRIPT, "tlm", ""));
    }
}
