package com.buddymc.buddy;

/**
 * Buddy 的单测要用登记处时共用的一步:引导 MC(方块注册表,原语要认方块),再照 {@link BuddyContent#init()} 同一份登记装上 Buddy 的全部 API
 * 组,和 Buddy API 自己的工具与几组。登记处与工具表是进程级的静态表,一个进程只装一次;各测试类都经这里装,不各装各的一份——装两次会撞名。
 */
public final class BuddyApiFixture {

    private static boolean installed;

    private BuddyApiFixture() {}

    public static synchronized void install() {
        if (installed) {
            return;
        }
        // 单测里没有加载器给的配置目录:花名册的停用名单放进这次测试专用的空目录
        try {
            java.nio.file.Path plugins = java.nio.file.Files.createTempDirectory("buddy-test-plugins-");
            plugins.toFile().deleteOnExit();
            com.buddymc.buddy.api.BuddyPlugins.useRoster(new com.buddymc.buddy.api.plugin.PluginRoster(
                    () -> new com.buddymc.buddy.api.plugin.PluginSwitches(new com.buddymc.buddy.api.store.JsonDoc(
                            plugins.resolve(com.buddymc.buddy.api.plugin.PluginSwitches.FILE),
                            com.buddymc.buddy.api.store.JsonDoc.Format.of(1),
                            com.buddymc.buddy.api.store.Io.direct(e -> {
                                throw e;
                            }))),
                    id -> com.buddymc.buddy.api.plugin.PluginRoster.Meta.NONE));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        BuddyContent.init();
        // 内置内容产品里由加载器从 jar 里的 buddy/ 交出去,单测从类路径上同一个目录交
        com.buddymc.buddy.api.BuddyPlugins.register(com.buddymc.buddy.api.BuddyPlugins.BUDDY,
                buddy -> buddy.bundleContent(resource("buddy")));
        // Buddy API 自己的工具与几组(跑脚本、装技能、记计划、札记四个工具,api、mc、task、module 四组)产品里在初始化时登记,单测里同一个
        // 入口登记一次
        com.buddymc.buddy.api.CommonClass.registerTools();
        com.buddymc.buddy.api.CommonClass.registerApi();
        installed = true;
    }

    private static java.nio.file.Path resource(String dir) {
        try {
            return java.nio.file.Path.of(BuddyApiFixture.class.getClassLoader().getResource(dir).toURI());
        } catch (java.net.URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }
}
