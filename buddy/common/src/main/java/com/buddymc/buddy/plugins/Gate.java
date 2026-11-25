package com.buddymc.buddy.plugins;

import com.buddymc.buddy.Constants;
import com.buddymc.buddy.api.BuddyPlugins;
import com.buddymc.buddy.api.plugin.PluginRoster;

import java.nio.file.Path;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 内嵌联动的闸门:<b>目标模组在场才装,不在就当不存在</b>。
 *
 * <h2>内嵌联动是什么</h2>
 * {@code plugins/} 下每一个都是独立的联动模组,只是被内嵌进这个 jar 一起发,省得玩家
 * 为了让同伴有张脸再去装第三个文件。登记方式和第三方插件<b>一字不差</b>——全部经
 * {@code BuddyPlugins.register} 那扇门;编译期看得见的东西也一样,它们的类路径上
 * 只有瘦 api jar,Buddy API 内部类够不着(见 buildSrc 的 buddy-plugin.gradle)。
 *
 * <h2>分工</h2>
 * 目标模组在不在、jar 里的一条路径对应哪个 {@link Path},只有加载器答得上,两样都由
 * 构造时注入;本类是三个加载器共用的那部分——判、装、定位随联动发的内容。清单在各加载器模块的
 * {@code Builtin} 里,它同时替联动做那几件加载器各不相同的事。
 *
 * <h2>为什么要多套一层</h2>
 * 直接传 {@code Runnable} 的话,{@code BuddyTlm::install} 这个方法引用在<b>创建
 * lambda 那一刻</b>就要解析方法句柄,{@code BuddyTlm} 当场被类加载——而它直接引用
 * 车万女仆的类,那个模组不在就是 {@code NoClassDefFoundError},闸门形同虚设。
 * 套一层之后,判据为假就永远走不到内层,那个类一次都不会被加载。
 *
 * <p>这个写法是社区惯例(Create 的 {@code Mods.executeIfInstalled} 是同一形状)。
 */
public final class Gate {

    private final Predicate<String> modLoaded;
    private final Function<String, Path> inJar;

    /**
     * @param modLoaded 问加载器:这个 mod id 装了没
     * @param inJar     问加载器:本模组 jar 里的这条路径对应哪个 {@link Path},没有这条路径给 null。
     *                  各加载器模块的 {@code ModJar.find}——Buddy 自己的 buddy/ 目录也从那里取
     */
    public Gate(Predicate<String> modLoaded, Function<String, Path> inJar) {
        this.modLoaded = modLoaded;
        this.inJar = inJar;
    }

    /**
     * 带内容(技能、Lua 模块)的联动。
     *
     * @param modId   目标模组;不在就整块跳过
     * @param plugin  联动的模块名({@code plugins/} 下的目录名,也是它登记时的名字空间),用来在花名册里认它、定位它自带的内容
     * @param body    延迟到判据为真之后才求值——理由见类注释
     */
    public void open(String modId, String plugin, Function<Path, Runnable> body) {
        if (!admit(plugin, modId)) return;
        install(plugin, () -> body.apply(contentRoot(plugin)).run());
    }

    /**
     * 不带内容的联动(它补的是已有的能力,用法由那个能力自己的描述讲清,比如穿戴来源):不去找内容目录,
     * 也就不会为"没有内容"报警。
     *
     * @param plugin 联动登记时的名字空间,用来在花名册里认它
     * @param body   延迟到判据为真之后才求值——理由见类注释
     */
    public void open(String modId, String plugin, Supplier<Runnable> body) {
        if (!admit(plugin, modId)) return;
        install(plugin, () -> body.get().run());
    }

    /**
     * <b>目标模组只在客户端</b>的联动(Litematica 这一类):不看这台加载器里目标模组在不在——服务器上它永远不在,而联动要在服务器上登记,
     * 模型才有得调。"有没有"由主人的客户端决定(见 {@link com.buddymc.buddy.api.plugin.ClientMods}):联动自己经
     * {@code BuddyPlugins.registerForClientMod} 登记,客户端按平台问目标模组、报给服务端。服主的停用名单照旧管它。
     *
     * @param modId  目标模组的 id,只用来在花名册里写它联动谁
     * @param plugin 联动的模块名(也是它登记时的名字空间)
     * @param body   登记时才求值,理由同 {@link #open(String, String, Function)}
     */
    public void openClientMod(String modId, String plugin, Function<Path, Runnable> body) {
        if (!BuddyPlugins.admit(PluginRoster.Source.BUNDLED, plugin, modId)) return;
        install(plugin, () -> body.apply(contentRoot(plugin)).run());
    }

    /**
     * 目标模组只在客户端、又不带内容(技能、Lua 模块)的联动(JEI 这一类):判据同 {@link #openClientMod(String, String, Function)},
     * 只是不去找内容目录,也就不会为"没有内容"报警。
     *
     * @param modId  目标模组的 id,只用来在花名册里写它联动谁
     * @param plugin 联动的模块名(也是它登记时的名字空间)
     * @param body   登记时才求值,理由同 {@link #open(String, String, Function)}
     */
    public void openClientMod(String modId, String plugin, Supplier<Runnable> body) {
        if (!BuddyPlugins.admit(PluginRoster.Source.BUNDLED, plugin, modId)) return;
        install(plugin, () -> body.get().run());
    }

    /**
     * 能不能装:目标模组在场,并且服主没在停用名单里关掉它。目标不在场的联动不算这台服务器上的插件,不进花名册;
     * 在场的先在花名册里报到,名单上的判断由花名册给。
     */
    private boolean admit(String plugin, String modId) {
        return modLoaded.test(modId) && BuddyPlugins.admit(PluginRoster.Source.BUNDLED, plugin, modId);
    }

    private void install(String plugin, Runnable run) {
        try {
            run.run();
            Constants.LOG.info("[buddy] integration connected: {}", plugin);
        } catch (Throwable t) {
            // 一个联动接不上不能带倒整个模组,也不能带倒别的联动;原因记进花名册,界面上看得到
            BuddyPlugins.failed(plugin, t);
            Constants.LOG.warn("[buddy] integration {} did not connect, the rest go on: {}", plugin, t.toString());
        }
    }

    /**
     * 一个带内容的联动自带的 {@code buddy/} 目录:{@code plugins/<模块名>/buddy/},里面是 {@code <库>/<命名空间>/<名字>},
     * 和独立发布的插件 jar 里的 {@code buddy/} 一个样;jar 里没有就 null,联动照装、只是不带内容——留一条 warn,
     * 说好要带的不能悄悄少了。
     *
     * <p>必须挂在 {@code plugins/<模块名>/} 底下——jar 是平的,源码树里 {@code plugins/ysm/} 那层前缀打包时就没了。
     * 直接放 {@code buddy/} 的话会和 Buddy 自己那份合并,而 Buddy 的内容是无条件同步的:没装 YSM 的服务器上也会出现
     * "怎么换 YSM 模型",纯噪音,而且照做也没用。
     *
     * <p>给的是整个 {@code buddy/} 目录而不是某一篇,所以一个联动想带什么就带什么,不用回来改这里。
     */
    private Path contentRoot(String plugin) {
        String path = "plugins/" + plugin + "/buddy";
        Path root = inJar.apply(path);
        if (root == null) {
            Constants.LOG.warn("[buddy] integration {}: content directory {} is not in the jar; tools as usual, no content", plugin, path);
        }
        return root;
    }
}
