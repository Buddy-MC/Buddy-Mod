package com.buddymc.buddy.api.sdk;

import com.buddymc.buddy.script.ApiError;
import com.buddymc.buddy.script.ErrorKind;
import com.buddymc.buddy.api.knowledge.KnowledgeKind;
import com.buddymc.buddy.api.knowledge.KnowledgeSources;

import java.util.List;

/**
 * {@code buddy.api}:API 自己的帮助。{@code buddy.api.help("buddy.work.dig")} 给一个函数的全部帮助,{@code buddy.api.help("buddy.work")}
 * 列一组;文字全由登记与模块里的注释生成({@link ApiDocs}),和系统提示里的索引、写错时附上的用法是同一份。
 */
public final class HelpApi {

    private HelpApi() {}

    /** 要谁的帮助。 */
    public record Help(@Doc("A function as the <api> index writes it (buddy.work.dig, buddy.move.walk), a group "
            + "(buddy.work), a namespace (buddy) or a module.") String name) {}

    @Fn("The help of a function (its signature, every argument, what it returns, examples, notes) or of a group or "
            + "module (one typed line per function), as text.")
    @Example("print(buddy.api.help(\"buddy.work.dig\"))")
    @Example("print(buddy.api.help(\"buddy.move\"))")
    @Note("Instant; it reads the API's own declarations and changes nothing.")
    public static String help(ServerCall call, Help args) {
        String text = ApiDocs.help(args.name(), com.buddymc.buddy.api.program.ServerPrograms.modulesOf(call.companion()));
        if (text == null) {
            throw new ApiError(ErrorKind.NOT_FOUND, "there is no function, group or module named " + args.name(),
                    "the <api> index lists every group; " + Call.of("buddy.api.help", "buddy.move") + " lists one.");
        }
        return text;
    }

    /** 要哪个动词的来源。 */
    public record Sources(@Doc("The verb: recipes, uses or info.") KnowledgeKind kind) {}

    /** 一个来源。 */
    @Doc("One source behind buddy.inv.recipes, buddy.inv.uses or buddy.inv.info.")
    public record SourceInfo(@Doc("Its name: the plugin that registered it; buddy is the game's own recipe list.") String id,
                             @Doc("The function that asks it.") String call,
                             @Doc("Where it answers: server, or client for your owner's client.") ApiFunction.Side side,
                             @Doc("The kind of information it adds.") String provides,
                             @Doc("What it cannot say, so a result has no value for these: never guessed.")
                             List<String> notProvided) {}

    @Fn("The sources behind buddy.inv.recipes, buddy.inv.uses or buddy.inv.info: who answers, where, what each adds and "
            + "cannot say.")
    @Example("for _, s in ipairs(buddy.api.sources(\"recipes\")) do print(s.id, s.side, s.provides) end")
    @Note("Instant and read-only; it lists what is registered now. Whether a source on your owner's client answers is "
            + "only known when it is asked: the verb's result says which source did not and why.")
    public static List<SourceInfo> sources(ServerCall call, Sources args) {
        return KnowledgeSources.of(args.kind()).stream().map(s -> new SourceInfo(s.id(), s.call(), s.side(), s.provides(),
                s.notProvided())).toList();
    }
}
