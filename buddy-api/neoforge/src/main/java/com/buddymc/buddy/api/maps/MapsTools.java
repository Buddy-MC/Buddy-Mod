package com.buddymc.buddy.api.maps;

import com.buddymc.buddy.api.entity.BuddyPlayer;
import com.buddymc.buddy.api.sdk.Doc;
import com.buddymc.buddy.api.sdk.Example;
import com.buddymc.buddy.api.sdk.Fn;
import com.buddymc.buddy.api.sdk.Note;
import com.buddymc.buddy.api.sdk.ServerCall;
import com.buddymc.maps.api.MapsApi;
import com.buddymc.maps.api.MapsObservation;
import com.buddymc.maps.api.SubjectKind;
import com.buddymc.maps.api.SubjectRef;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Buddy 侧对 maps-api 的只读消费。
 *
 * <p>第一版只开放方块观察；动作、任务和事件由后续接口加入。
 */
public final class MapsTools {

    private MapsTools() {}

    /** 观察哪个方块。 */
    public record Observe(
            @Doc("Currently only block.") Optional<String> kind,
            @Doc("Dimension id; omit for the dimension you are in.") Optional<String> dimension,
            @Doc("Block x.") int x,
            @Doc("Block y.") int y,
            @Doc("Block z.") int z) {}

    /** 观察结果；字段值统一转成字符串，保留 Provider 的 snake_case 名字。 */
    public record Observed(boolean ok, String failure_code, String message, Map<String, String> state) {}

    @Fn("Read a MAPS Part II observation for a block, when a Provider supports it.")
    @Example("buddy.maps.observe({kind=\"block\", x=120, y=64, z=-35})")
    @Note("Read-only. It does not open a menu or move you. No provider returns ok=false with no_provider.")
    public static Observed observe(ServerCall call, Observe args) {
        BuddyPlayer her = call.her();
        String dimension = args.dimension().orElseGet(() -> her.level().dimension().location().toString());
        SubjectRef subject = SubjectRef.block(
                her.getServer() == null ? "server" : her.getServer().getWorldData().getLevelName(),
                dimension, args.x(), args.y(), args.z());
        MapsObservation observation = MapsApi.observe(subject);
        Map<String, String> state = new LinkedHashMap<>();
        observation.state().forEach((key, value) -> state.put(key, String.valueOf(value)));
        return new Observed(observation.ok(), observation.failureCode(), observation.message(), state);
    }
}
