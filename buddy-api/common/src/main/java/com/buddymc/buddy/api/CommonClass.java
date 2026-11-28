package com.buddymc.buddy.api;

import com.buddymc.buddy.api.agent.tool.ToolRegistry;
import com.buddymc.buddy.api.platform.Services;

/**
 * Loader-agnostic mod init. Called once from each platform's mod entry point
 * after the loader has finished registry-registration (entity types, payloads,
 * etc.). Everything that depends on the {@code Services} surface or that is
 * pure data-side initialisation lives here.
 */
public class CommonClass {

    public static void init() {
        Constants.LOG.info("[buddy] common init on {} ({})",
                Services.platform().getPlatformName(), Services.platform().getEnvironmentName());

        // 老版本落盘格式的搬运先行——必须在任何消费方读盘之前。
        java.nio.file.Path buddyDir = BuddyPaths.config();
        com.buddymc.buddy.api.config.ConfigMigrations.run(buddyDir);

        registerTools();
        registerApi();
        wireTaskMachine();
        wireRegistrationChanges();
        com.buddymc.buddy.api.seat.ServerSeats.register();
    }

    /**
     * 排程机器的 Buddy API 侧接线:生命周期与任务调度的对接,以及 Buddy API 自带的姿态链进本能名册。
     * 链/任务执行器/工具是内容,由 Buddy 或第三方在各自 init 注册
     * ({@link com.buddymc.buddy.api.task.BrainChains} /
     * {@link com.buddymc.buddy.api.task.TaskFactory})。
     */
    private static void wireTaskMachine() {
        // Buddy API 自己也走同一扇门(宿主的作用域),和插件用的是同一套事件与指令登记——没有"内部另有一条捷径"。
        com.buddymc.buddy.api.BuddyPlugins.registerHost(buddy -> {
            buddy.on(com.buddymc.buddy.api.CompanionEvent.DEATH,
                    com.buddymc.buddy.api.task.CompanionTickDispatcher::clearActiveTask);
            buddy.on(com.buddymc.buddy.api.CompanionEvent.SPAWN,
                    com.buddymc.buddy.api.task.CompanionTickDispatcher::onCompanionSpawned);
            buddy.on(com.buddymc.buddy.api.CompanionEvent.REMOVE,
                    com.buddymc.buddy.api.task.CompanionTickDispatcher::onCompanionRemoved);
        });
        // Buddy API 自带姿态链的名册文书:提示词总览里的一行。
        com.buddymc.buddy.api.task.reflex.ReflexRegistry.register(
                new com.buddymc.buddy.api.task.chain.SpeakingLookChain());
        com.buddymc.buddy.api.task.reflex.ReflexRegistry.register(
                new com.buddymc.buddy.api.task.chain.FloatChain());
    }

    /**
     * 登记变了(花名册装上或撤回了一个插件)之后:已经发给玩家的 {@code /buddy} 指令树是服务器发的一份拷贝,在服务器线程上重发。
     * 系统提示、帮助与脚本目录每次都从当前的表现算,不用跟着动。
     */
    private static void wireRegistrationChanges() {
        com.buddymc.buddy.api.plugin.Registrations.onChanged(() -> {
            net.minecraft.server.MinecraftServer server = com.buddymc.buddy.api.platform.ServerLifecycle.running();
            if (server != null) {
                server.execute(() -> com.buddymc.buddy.api.entity.BuddyCommands.resend(server));
            }
        });
    }

    /**
     * Buddy API 自己登记她的四个工具:跑一段程序(名字随脚本语言)、装技能、记计划、记札记。作用于世界的是程序里的 API 函数,不加工具;只管
     * 大脑自己的事、不碰世界的才是工具。
     */
    public static void registerTools() {
        ToolRegistry.register(new com.buddymc.buddy.api.agent.tool.ScriptTool());
        ToolRegistry.register(new com.buddymc.buddy.api.agent.tool.SkillTool());
        ToolRegistry.register(new com.buddymc.buddy.api.agent.tool.TodoTool());
        ToolRegistry.register(new com.buddymc.buddy.api.agent.tool.MemoryTool());
        Constants.LOG.info("[buddy] registered {} tool(s)", ToolRegistry.size());
    }

    /**
     * Buddy API 自己的几组 API 函数,走宿主自己的登记({@code BuddyPlugins.registerHost}),和 Buddy 与插件登记进同一张表:{@code api}(帮助)、{@code mc}(原版与模组的
     * 指令)、{@code task}(手上的活与表)、{@code module}(Lua 模块)。它们属于 Buddy API:谁登记了函数,谁都指望帮助与这几样在。
     */
    public static void registerApi() {
        com.buddymc.buddy.api.BuddyPlugins.registerHost(buddy -> {
            buddy.api("api", "The API itself: the typed signatures of a group's or a module's functions, or one "
                    + "function in full.", com.buddymc.buddy.api.sdk.HelpApi.class);
            buddy.api("mc", "Minecraft and mod commands, as a player types them in chat, with your owner's permission "
                    + "level.", com.buddymc.buddy.api.mc.McApi.class);
            buddy.api("permission", "What your owner lets you do to the world: read it, tighten it yourself, ask "
                    + "your owner to loosen it.", com.buddymc.buddy.api.permission.PermissionApi.class);
            buddy.api("task", "The background task and your pending timers.", com.buddymc.buddy.api.task.TaskApi.class);
            buddy.api("talk", "Speaking from inside a program: short progress lines that ride along with the "
                    + "action instead of costing another turn.", com.buddymc.buddy.api.talk.TalkApi.class);
            // 第 4 层空闲姿态：没活时站着摇头/四处看，偶尔摆手。纯服务端 tick，不调 LLM/MSP；
            // 节奏/开关见 config/buddy/server/idle.json。
            com.buddymc.buddy.api.task.IdlePoses.register(100,
                    com.buddymc.buddy.api.task.idle.IdleLookPose::new);
            buddy.api(com.buddymc.buddy.api.script.ModuleApi.GROUP, "Modules — functions written in "
                    + com.buddymc.buddy.script.ScriptEngine.IN_USE.language() + " that programs use by name, kept "
                    + "as files (buddy/work.lua is buddy.work): the built-in ones, your own, "
                    + "and how the programs that used them went.", com.buddymc.buddy.api.script.ModuleApi.class);
        });
    }
}
