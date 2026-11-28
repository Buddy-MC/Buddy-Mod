package com.buddymc.buddy.api.seat;

import com.buddymc.buddy.api.CompanionEvent;
import com.buddymc.buddy.api.Constants;
import com.buddymc.buddy.api.entity.CompanionEvents;
import com.buddymc.buddy.api.agent.inbox.EventQueue;
import com.buddymc.buddy.api.event.BuddyEvents;
import com.buddymc.buddy.api.network.BuddyNetwork;
import com.buddymc.buddy.api.network.Wire;
import com.buddymc.buddy.api.entity.CompanionRegistry;
import com.buddymc.buddy.api.network.payload.SeatPayload;
import com.buddymc.buddy.api.platform.ServerLifecycle;
import com.buddymc.buddy.api.plugin.Registrations;
import com.buddymc.buddy.api.program.ClientTransport;
import com.buddymc.buddy.mcp.rpc.RpcException;
import com.buddymc.buddy.mcp.rpc.RpcMessage;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;
import java.util.concurrent.Executors;

/**
 * 这个服务器上的座位({@link Seats})接到服务端的各处:网络来的包、玩家断线、身体进世界、发给她的事件、注册表的变化、服务器的起停。
 * 座位本身不认识这些,接线只在这里。
 */
public final class ServerSeats {

    private static final ServerSeatWorld WORLD = new ServerSeatWorld();
    /** 客户端的请求在虚拟线程上处理:停在等程序结局、等主线程上不占平台线程。 */
    private static final Seats SEATS = new Seats(WORLD, Executors.newVirtualThreadPerTaskExecutor());

    private ServerSeats() {}

    /** 模组初始化时调一次。 */
    public static void register() {
        ServerLifecycle.onStarted(server -> {
            WORLD.start(server, SEATS.transport());
            // 目标模组只在客户端的联动,按主人的客户端提供什么显示给她的名字空间:同伴到主人的对应在这里接上
            com.buddymc.buddy.api.plugin.ClientMods.bindOwners(companion -> {
                CompanionRegistry.Entry entry = CompanionRegistry.get(server).find(companion);
                return entry == null ? null : entry.owner();
            });
        });
        ServerLifecycle.onStopped(() -> {
            SEATS.clear();
            WORLD.stop();
        });
        ServerLifecycle.onReloaded(server -> SEATS.catalogChanged());
        Registrations.onChanged(SEATS::catalogChanged);
        CompanionEvents.subscribe(CompanionEvent.SPAWN, body -> SEATS.bodyEntered(body.getUUID()));
        BuddyEvents.onDelivered(SEATS::publish);
    }

    /**
     * 没有真网络的地方(GameTest、评测)把一个客户端接到这台服务器的座位上,作为玩家 {@code player} 的连接:消息照线上的样子过一遍
     * ({@link SeatPipe}),服务端那头是产品里同一份座位表。
     */
    public static SeatPipe pipe(UUID player, java.util.concurrent.Executor clientMain,
                                java.util.concurrent.Executor clientHandlers) {
        return SeatPipe.connect(SEATS, player, clientMain, clientHandlers);
    }

    /** 程序里的客户端函数向主人客户端发反向请求走这里。 */
    public static ClientTransport transport() {
        return SEATS.transport();
    }

    /**
     * 一位玩家的客户端发来座位上的一条消息。在网络线程上调(见 {@code BuddyNetwork} 里这个包的登记):解码在这里,请求的处理交给
     * 座位的处理线程,不占服务端主线程。读不成的消息丢弃——没有编号可答复。
     */
    public static void received(SeatPayload payload, ServerPlayer player) {
        RpcMessage message;
        try {
            message = payload.message();
        } catch (RpcException unreadable) {
            Constants.LOG.warn("[buddy-seat] dropped an unreadable message from {}: {}", player.getUUID(),
                    unreadable.getMessage());
            return;
        }
        SEATS.connectionOf(player.getUUID(),
                reply -> BuddyNetwork.sendToPlayer(player, SeatPayload.frame(Wire.TO_CLIENT, reply)))
                .receive(message);
    }

    /** 这位玩家断线了。 */
    public static void left(UUID player) {
        SEATS.left(player);
    }

    /** 她的座位上此刻有没有人坐:她的创建者的客户端连着、坐上了。 */
    public static boolean occupied(UUID companion) {
        return SEATS.seated(companion) != null;
    }

    /** 她最近一段程序用的那一套模块:服务端自己起的程序({@code ServerPrograms#launch})借用它。 */
    public static com.buddymc.buddy.api.script.Modules modules(UUID companion) {
        return SEATS.modules(companion);
    }

    /** 她此刻的样子:座位上 {@code state/get} 给的那一份。 */
    public static SeatState state(UUID companion) {
        return WORLD.state(companion);
    }

    /**
     * 她的话经服务端同一个出口说出来(主线程):程序里的 {@code buddy.talk.say} 用它,和 MSP 的 {@code buddy_say}、
     * 座位上的回话走同一处,客户端从不碰聊天。任意线程可调,话在主线程上说出。
     */
    public static void say(UUID companion, String text, com.buddymc.buddy.api.talk.Spoken spoken) {
        WORLD.main().execute(() -> WORLD.say(companion, text, spoken));
    }

    /** 世界上没有哪一个身体发出、却要告诉她的一件事(别的成员离开了会话……):盖上此刻的时刻,送进她的座位。 */
    public static void tell(UUID companion, String type, String text) {
        SEATS.publish(companion, BuddyEvents.entry(WORLD.dayTime(), type, null, text, System.currentTimeMillis(), false));
    }

    /**
     * 别人对她说的话送到她的座位(主线程):{@code entry} 是给模型看的那一条,{@code spoken} 是谁说的、在哪儿说的。
     * 座位上没人时攒在发件箱里,创建者回来补上。
     */
    public static void hear(UUID companion, EventQueue.Entry entry, com.buddymc.buddy.api.talk.Spoken spoken) {
        SEATS.publish(companion, entry, spoken);
    }

    /** 此刻的游戏里的时刻:造事件条目盖的那一个。 */
    public static long dayTime() {
        return WORLD.dayTime();
    }

    /** 任务槽说她在做什么:她的样子里手上那件活照它写。 */
    public static void task(UUID companion, com.buddymc.buddy.api.agent.request.TaskReport report) {
        WORLD.task(companion, report);
    }

    /** 这只同伴被遣散了。 */
    public static void dismissed(UUID companion) {
        WORLD.forget(companion);
        SEATS.dismissed(companion);
    }
}
