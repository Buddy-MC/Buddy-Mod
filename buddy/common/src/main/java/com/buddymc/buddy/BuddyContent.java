package com.buddymc.buddy;

import com.buddymc.buddy.api.agent.tool.ToolRegistry;
import com.buddymc.buddy.api.task.TaskFactory;
import com.buddymc.buddy.debug.PathDebugPayload;
import com.buddymc.buddy.task.build.BuildCompanionTask;
import com.buddymc.buddy.task.build.BuildTaskRecord;
import com.buddymc.buddy.task.inventory.DropCompanionTask;
import com.buddymc.buddy.task.inventory.DropItemsTaskRecord;
import com.buddymc.buddy.task.inventory.EatCompanionTask;
import com.buddymc.buddy.task.inventory.EatItemTaskRecord;
import com.buddymc.buddy.task.inventory.EquipCompanionTask;
import com.buddymc.buddy.task.inventory.EquipTaskRecord;
import com.buddymc.buddy.task.fish.FishCompanionTask;
import com.buddymc.buddy.task.fish.FishTaskRecord;
import com.buddymc.buddy.task.combat.AttackCompanionTask;
import com.buddymc.buddy.task.combat.AttackTaskRecord;
import com.buddymc.buddy.task.interact.InteractAtCompanionTask;
import com.buddymc.buddy.task.interact.InteractAtTaskRecord;
import com.buddymc.buddy.task.interact.PourFluidCompanionTask;
import com.buddymc.buddy.task.interact.PourFluidTaskRecord;
import com.buddymc.buddy.task.interact.InteractEntityCompanionTask;
import com.buddymc.buddy.task.interact.InteractEntityTaskRecord;
import com.buddymc.buddy.task.locate.LocateBiomeCompanionTask;
import com.buddymc.buddy.task.locate.LocateBiomeTaskRecord;
import com.buddymc.buddy.task.locate.LocateStructureCompanionTask;
import com.buddymc.buddy.task.locate.LocateStructureTaskRecord;
import com.buddymc.buddy.task.dig.DigTaskRecord;
import com.buddymc.buddy.task.dig.DigCompanionTask;
import com.buddymc.buddy.task.move.MoveToCompanionTask;
import com.buddymc.buddy.task.move.MoveToTaskRecord;

/**
 * Loader-agnostic init for the Buddy tool pack — the worked example
 * of how a mod adds tools to Buddy API. Each loader entry
 * point calls {@link #init()} once (on both sides: a dedicated server runs the
 * task bodies), then registers its own server-tick hooks for the tools that need
 * per-tick server work (scans, the pathfinder caches).
 *
 * <p>Things plug into Buddy API here:
 * <ul>
 *   <li>command groups — registered through the plugin door, the same one third-party
 *       packs use; every action becomes a function of the script API, so the only model tool
 *       is Buddy API's script tool;</li>
 *   <li>task runners — each {@code TaskRecord} type an action emits is paired with the
 *       {@code CompanionTask} that runs it, via {@link TaskFactory#register};</li>
 *   <li>the survival chains ({@link com.buddymc.buddy.api.task.BrainChains}) and their
 *       entries in the reflex roster;</li>
 *   <li>vanilla armour as the first gear source.</li>
 * </ul>
 */
public final class BuddyContent {

    private static boolean initialised = false;
    /** Buddy 的内容这次启动装上了没有:停用名单关了它就是 false。各加载器入口挂钩子、登记包都问这一个答案。 */
    private static boolean installed = false;

    /** Buddy 在插件那扇门里的手柄(名字空间 {@code buddy}),登记时拿到,运行中发事件用。 */
    private static volatile com.buddymc.buddy.api.BuddyApi api;

    /** Buddy 的 {@link com.buddymc.buddy.api.BuddyApi}。{@link #init()} 之后才有。 */
    public static com.buddymc.buddy.api.BuddyApi api() {
        com.buddymc.buddy.api.BuddyApi handle = api;
        if (handle == null) {
            throw new IllegalStateException("BuddyContent.init() has not run");
        }
        return handle;
    }

    /**
     * Buddy 的内容在门外也登记了东西(工具与任务执行器、本能链、网络包、每刻钩子),卸下它要重启:登记时声明,花名册据此不在运行中撤它。
     */
    private static final com.buddymc.buddy.api.plugin.PluginRoster.Unloading NEEDS_RESTART =
            com.buddymc.buddy.api.plugin.PluginRoster.Unloading.NEEDS_RESTART;

    private BuddyContent() {}

    /**
     * 装 Buddy 的内容。返回装上了没有——服主在停用名单里关了 Buddy 就不装,加载器入口随之不挂 Buddy 的每刻钩子、不登记它的包。
     */
    public static boolean init() {
        if (initialised) return installed;
        initialised = true;
        // Buddy 是插件之一:服主在停用名单里关了它,这次启动它的内容一样不装,引擎照常起来
        if (!com.buddymc.buddy.api.BuddyPlugins.admit(com.buddymc.buddy.api.plugin.PluginRoster.Source.BUNDLED,
                com.buddymc.buddy.api.BuddyPlugins.BUDDY, "")) {
            Constants.LOG.info("[buddy-content] switched off in the plugin list; not installed");
            return false;
        }
        registerTools();
        registerTaskRunners();
        // 原版四件甲是第一处穿戴来源,和模组的饰品栏走同一扇门;内嵌联动在这之后才开闸,所以原版排在最前
        com.buddymc.buddy.api.BuddyPlugins.register(com.buddymc.buddy.api.BuddyPlugins.BUDDY, NEEDS_RESTART, buddy ->
                buddy.registerGear(new com.buddymc.buddy.gear.VanillaArmor()));
        registerReflexes();
        enlistReflexRoster();
        // 寻路调试开关挂在 /buddy 下
        com.buddymc.buddy.api.BuddyPlugins.register(com.buddymc.buddy.api.BuddyPlugins.BUDDY, NEEDS_RESTART, buddy ->
                buddy.command(com.buddymc.buddy.debug.PathCommands.verb()));
        Constants.LOG.info("[buddy-content] registered {} tool(s), {} task type(s); survival chains enabled",
                ToolRegistry.size(), TaskFactory.size());
        installed = true;
        return true;
    }

    /**
     * 登记 Buddy 的网络包(寻路调试的下行包),各加载器入口在 {@link #init()} 之后调一次。不并进 init:单测只要登记处,
     * 没有平台的网络服务。处理体由客户端入口挂上({@code PathDebugPayload.onClient});包是可选的,原版客户端没有它也进得来。
     */
    public static void registerNetwork() {
        com.buddymc.buddy.api.platform.Services.network().registerServerToClient(PathDebugPayload.TYPE,
                PathDebugPayload.STREAM_CODEC, PathDebugPayload::handle);
    }

    /**
     * 把 Buddy 的五条生存本能链插进 Buddy API 的竞价调度(链登记口)。
     *
     * <p>TODO 这是特化:这里和 {@code BuddyReflexes.registerAll} 直接调 {@code BrainChains}、{@code ReflexRegistry},
     * 没有走插件那扇门({@code BuddyApi});门上开出登记本能链的口子后,改成从门登记。
     */
    private static void registerReflexes() {
        // 注册号小的先问 —— 与原版 addGoal(int priority, goal) 同一惯例:摔落缓冲 > 换气 > 逃跑 > 自卫 > 脱困。
        // 逃跑压过自卫:扛不住时先跑,跑不掉它让出身体,自卫接着打。
        // 本能之间的先后是固定的,不随世界状态变,所以是一个序号,不是一个要现算的出价。
        //
        // 正在坠落是最迫近的死法,所以摔落缓冲压过一切;卡住只是烦人,绝不该压过
        // 打架 —— 这条排序是有单测守着的(ReflexOrderTest)。
        com.buddymc.buddy.api.task.BrainChains.register(10,
                com.buddymc.buddy.task.chain.MLGChain::new);
        com.buddymc.buddy.api.task.BrainChains.register(20,
                com.buddymc.buddy.task.chain.BreathChain::new);
        com.buddymc.buddy.api.task.BrainChains.register(25,
                com.buddymc.buddy.task.chain.FleeChain::new);
        com.buddymc.buddy.api.task.BrainChains.register(30,
                com.buddymc.buddy.task.chain.MobDefenseChain::new);
        com.buddymc.buddy.api.task.BrainChains.register(50,
                com.buddymc.buddy.task.chain.UnstuckChain::new);
    }

    /**
     * The reflex roster (constitution §6): enlist Buddy's instincts — the five survival
     * chains — so their one-line self-descriptions reach the prompt. Runs on BOTH sides
     * like the rest of init.
     */
    private static void enlistReflexRoster() {
        com.buddymc.buddy.task.reflex.BuddyReflexes.registerAll();
    }

    /**
     * Buddy 自己的 API 组,和插件走同一扇门({@code BuddyPlugins.register})。
     */
    private static void registerTools() {
        com.buddymc.buddy.api.BuddyPlugins.register(com.buddymc.buddy.api.BuddyPlugins.BUDDY, NEEDS_RESTART, buddy -> {
            api = buddy;
            com.buddymc.buddy.tools.perception.StatusApi.install(buddy);
            com.buddymc.buddy.tools.perception.ScanApi.install(buddy);
            com.buddymc.buddy.tools.locate.LocateApi.install(buddy);
            com.buddymc.buddy.tools.work.MoveApi.install(buddy);
            com.buddymc.buddy.tools.work.WorkApi.install(buddy);
            com.buddymc.buddy.tools.work.BuildApi.install(buddy);
            com.buddymc.buddy.tools.shape.ShapeApi.install(buddy);
            com.buddymc.buddy.tools.work.FightApi.install(buddy);
            com.buddymc.buddy.tools.interact.UseApi.install(buddy);
            com.buddymc.buddy.tools.station.ContainerApi.install(buddy);
            com.buddymc.buddy.tools.station.FurnaceApi.install(buddy);
            com.buddymc.buddy.tools.station.EnchantApi.install(buddy);
            com.buddymc.buddy.tools.station.AnvilApi.install(buddy);
            com.buddymc.buddy.tools.station.StonecutterApi.install(buddy);
            com.buddymc.buddy.tools.station.LoomApi.install(buddy);
            com.buddymc.buddy.tools.station.TradeApi.install(buddy);
            com.buddymc.buddy.tools.station.BeaconApi.install(buddy);
            com.buddymc.buddy.tools.station.LecternApi.install(buddy);
            com.buddymc.buddy.tools.station.CrafterApi.install(buddy);
            com.buddymc.buddy.tools.station.BrewingApi.install(buddy);
            com.buddymc.buddy.tools.station.SmithingApi.install(buddy);
            com.buddymc.buddy.tools.station.GrindstoneApi.install(buddy);
            com.buddymc.buddy.tools.station.CartographyApi.install(buddy);
            com.buddymc.buddy.tools.inventory.InvApi.install(buddy);
            com.buddymc.buddy.tools.inventory.GearApi.install(buddy);
            com.buddymc.buddy.tools.inventory.CreativeApi.install(buddy);
            com.buddymc.buddy.tools.time.TimeApi.install(buddy);
            // 原版的弓与弩是远程武器的两个提供者,和模组的枪走同一张表(弓先登记,同档里排在弩前)
            buddy.rangedWeapon(com.buddymc.buddy.task.combat.VanillaRanged.BOW);
            buddy.rangedWeapon(com.buddymc.buddy.task.combat.VanillaRanged.CROSSBOW);
            // "这是什么"原版的那几样回答者(方块:告示牌的字、里面存着什么、炉子的进度;实体:村民的职业、驯没驯服、穿的拿的),
            // 和模组的回答者走同一扇门、同样的问题
            com.buddymc.buddy.describe.VanillaDescribers.install(buddy);
            // "这只实体是谁的"原版的那一个回答(驯服记录),和"这一下右键会对世界做什么"原版的那几种物品(方块物品、桶、打火石、
            // 火焰弹):权限层自己不认东西,实体的主人、鼠标按之前问的动作都从这里来
            com.buddymc.buddy.rule.VanillaOwners.install(buddy);
            com.buddymc.buddy.act.VanillaClicks.install(buddy);
        });
    }


    private static void registerTaskRunners() {
        TaskFactory.register(MoveToTaskRecord.class, (p, r) -> new MoveToCompanionTask(p, r));
        TaskFactory.register(com.buddymc.buddy.task.move.FollowTaskRecord.class,
                (p, r) -> new com.buddymc.buddy.task.move.FollowCompanionTask(p, r));
        TaskFactory.register(DigTaskRecord.class, (p, r) -> new DigCompanionTask(p, r));
        TaskFactory.register(EquipTaskRecord.class, (p, r) -> new EquipCompanionTask(p, r));
        TaskFactory.register(com.buddymc.buddy.task.inventory.UnequipTaskRecord.class,
                (p, r) -> new com.buddymc.buddy.task.inventory.UnequipCompanionTask(p, r));
        TaskFactory.register(DropItemsTaskRecord.class, (p, r) -> new DropCompanionTask(p, r));
        TaskFactory.register(com.buddymc.buddy.task.wait.WaitTaskRecord.class,
                (p, r) -> new com.buddymc.buddy.task.wait.WaitCompanionTask(p, r));
        TaskFactory.register(EatItemTaskRecord.class, (p, r) -> new EatCompanionTask(p, r));
        TaskFactory.register(AttackTaskRecord.class, (p, r) -> new AttackCompanionTask(p, r));
        TaskFactory.register(FishTaskRecord.class, (p, r) -> new FishCompanionTask(p, r));
        TaskFactory.register(BuildTaskRecord.class, (p, r) -> new BuildCompanionTask(p, r));
        TaskFactory.register(InteractAtTaskRecord.class, (p, r) -> new InteractAtCompanionTask(p, r));
        TaskFactory.register(PourFluidTaskRecord.class, (p, r) -> new PourFluidCompanionTask(p, r));
        com.buddymc.buddy.task.station.StationCompanionTask.register();
        TaskFactory.register(InteractEntityTaskRecord.class, (p, r) -> new InteractEntityCompanionTask(p, r));
        TaskFactory.register(LocateStructureTaskRecord.class, (p, r) -> new LocateStructureCompanionTask(p, r));
        TaskFactory.register(LocateBiomeTaskRecord.class, (p, r) -> new LocateBiomeCompanionTask(p, r));
    }
}
