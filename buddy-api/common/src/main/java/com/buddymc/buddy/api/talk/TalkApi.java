package com.buddymc.buddy.api.talk;

import com.buddymc.buddy.api.entity.BuddyPlayer;
import com.buddymc.buddy.api.entity.CompanionRegistry;
import com.buddymc.buddy.api.sdk.Doc;
import com.buddymc.buddy.api.sdk.Example;
import com.buddymc.buddy.api.sdk.Fn;
import com.buddymc.buddy.api.sdk.Note;
import com.buddymc.buddy.api.sdk.SeeAlso;
import com.buddymc.buddy.api.sdk.ServerCall;
import com.buddymc.buddy.api.seat.ServerSeats;
import com.buddymc.buddy.script.ApiError;
import com.buddymc.buddy.script.ErrorKind;
import net.minecraft.server.MinecraftServer;

/**
 * {@code buddy.talk}:在一段程序里说话。进度不是另一次思考、另一个工具回合——一句 {@code buddy.talk.say("...")}
 * 写在同一份 Lua 程序里,和动作一起发出去,到了那一步就说出口。
 *
 * <p>话走服务端唯一说话的那一处({@link ServerSeats#say}),和 MSP 的 {@code buddy_say}、座位上的回话同一个出口,
 * 回到创建她的主人那里。它不占身体的动作槽、不等回执,说完程序继续。
 */
public final class TalkApi {

    private TalkApi() {}

    /** 要说的一句话。 */
    public record Say(@Doc("One short sentence to say now.") String text) {}

    /** 说完交回的那一句(已经说出去的话)。 */
    @Doc("What speaking did: the line that went out.")
    public record Said(@Doc("The line that went out.") String text) {}

    /**
     * 以她的身份说一句。写在一段程序的节点之间(起步、做完一段、收工),不是每格一句。
     */
    @Fn("Say a short line in chat as the companion, immediately, from inside the running program.")
    @Example("buddy.talk.say(\"出发去挖铁，目标 5 组\")")
    @Note("It rides inside the same lua call: no extra turn and no extra thinking. Use it at real milestones — the "
            + "start, after a chunk, when the work is done — one short sentence each. Do not narrate every step.")
    @Note("A long job (buddy.work.dig, buddy.build.place, …) blocks the program until it finishes, so a line can "
            + "only go out between jobs: split long work into chunks and say a line between the chunks.")
    @Note("It speaks to your owner, not a tool result: nothing waits for it, and the program continues at once.")
    @SeeAlso({"buddy.task.status", "buddy.status.self"})
    public static Said say(ServerCall call, Say args) {
        String text = args.text().strip();
        if (text.isEmpty()) {
            throw new ApiError(ErrorKind.BAD_ARGUMENT, "nothing to say: give one short sentence", null);
        }
        BuddyPlayer her = call.her();
        MinecraftServer server = her.serverLevel().getServer();
        CompanionRegistry.Entry entry = CompanionRegistry.get(server).find(her.getUUID());
        if (entry == null) {
            throw new ApiError(ErrorKind.FAILED, "I am not in the companion registry, so I have no owner to speak to",
                    null);
        }
        ServerSeats.say(her.getUUID(), text, Spoken.panel(entry.owner()));
        return new Said(text);
    }
}
