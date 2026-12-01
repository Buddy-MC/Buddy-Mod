package com.buddymc.maps.api;

import java.util.List;
import java.util.Optional;

/**
 * MAPS Part II 的进程内入口。
 *
 * <p>模组作者（Provider）在初始化时 {@link #register(MapsProvider)}；
 * Buddy 或其他 Agent 宿主（Consumer）用 {@link #observe(SubjectRef)}
 * 读取快照。这里没有 HTTP、MSP、AI 或 Buddy 类型。
 */
public final class MapsApi {

    private static final MapsRegistry REGISTRY = new MapsRegistry();

    private MapsApi() {}

    public static void register(MapsProvider provider) {
        REGISTRY.register(provider);
    }

    public static List<MapsProvider> providers() {
        return REGISTRY.providers();
    }

    public static Optional<MapsProvider> find(SubjectRef subject) {
        return REGISTRY.find(subject);
    }

    public static MapsObservation observe(SubjectRef subject) {
        return REGISTRY.observe(subject);
    }
}
