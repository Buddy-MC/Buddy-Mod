package com.buddymc.maps.api;

import java.util.Map;
import java.util.Objects;

/**
 * 一个可跨 Hand、跨宿主传递的 Subject 引用。
 *
 * <p>它刻意不引用任何 Minecraft 类：同一份引用要能从服务端 Provider 传到
 * Consumer、再传到 Brain，而不是把一个 {@code BlockEntity} 或 {@code Entity}
 * 对象塞进协议。
 *
 * <p>{@link #locator()} 放定位所需的最少字段：
 * <ul>
 *   <li>block: {@code x, y, z}</li>
 *   <li>entity: {@code uuid}</li>
 *   <li>item: {@code owner, slot}，或 {@code stack_uuid}</li>
 *   <li>menu: {@code session, container_id}</li>
 *   <li>network: {@code id} / {@code anchor}</li>
 * </ul>
 *
 * <p>{@link #id()} 是同一 kind 内的稳定身份，用于日志、审计与去重；
 * 真正的可达性仍由服务端的 MC 校验（reach、stillValid、实体存活）决定。
 */
public record SubjectRef(
        SubjectKind kind,
        String id,
        String worldKey,
        String dimension,
        Map<String, String> locator) {

    public SubjectRef {
        Objects.requireNonNull(kind, "kind");
        id = requireText(id, "id");
        worldKey = requireText(worldKey, "worldKey");
        dimension = requireText(dimension, "dimension");
        locator = Map.copyOf(Objects.requireNonNull(locator, "locator"));
    }

    public static SubjectRef block(String worldKey, String dimension, int x, int y, int z) {
        return new SubjectRef(SubjectKind.BLOCK, x + "," + y + "," + z, worldKey, dimension,
                Map.of("x", Integer.toString(x), "y", Integer.toString(y), "z", Integer.toString(z)));
    }

    public static SubjectRef entity(String worldKey, String dimension, String uuid) {
        return new SubjectRef(SubjectKind.ENTITY, requireText(uuid, "uuid"), worldKey, dimension,
                Map.of("uuid", uuid));
    }

    public static SubjectRef item(String worldKey, String dimension, String owner, String slot) {
        return new SubjectRef(SubjectKind.ITEM, owner + ":" + slot, worldKey, dimension,
                Map.of("owner", requireText(owner, "owner"), "slot", requireText(slot, "slot")));
    }

    public static SubjectRef menu(String worldKey, String dimension, String session, long containerId) {
        return new SubjectRef(SubjectKind.MENU, session + ":" + containerId, worldKey, dimension,
                Map.of("session", requireText(session, "session"),
                        "container_id", Long.toString(containerId)));
    }

    public static SubjectRef network(String worldKey, String dimension, String id) {
        return new SubjectRef(SubjectKind.NETWORK, requireText(id, "id"), worldKey, dimension,
                Map.of("id", id));
    }

    /** 日志/审计用的短身份；不是协议字段。 */
    public String shortName() {
        return kind.name().toLowerCase() + ":" + id;
    }

    private static String requireText(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }
}
