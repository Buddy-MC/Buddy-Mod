package com.buddymc.maps.api;

import java.util.Map;
import java.util.Objects;

/**
 * 一次只读观察的结果。
 *
 * <p>Provider 不应把“读失败”伪装成空状态：没有 Provider、目标不在了、
 * 区块卸载、权限拒绝，都要有稳定的 {@code failureCode}。
 *
 * <p>成功时 {@code state} 是 snake_case 的字段表；具体字段由 Provider 的
 * 能力描述约定。这里不预定义机器、载具或物品的字段。
 */
public record MapsObservation(
        boolean ok,
        Map<String, Object> state,
        String failureCode,
        String message) {

    public MapsObservation {
        state = Map.copyOf(Objects.requireNonNull(state, "state"));
        failureCode = failureCode == null ? "" : failureCode;
        message = message == null ? "" : message;
    }

    public static MapsObservation observed(Map<String, Object> state) {
        return new MapsObservation(true, state, "", "");
    }

    public static MapsObservation failed(String failureCode, String message) {
        if (failureCode == null || failureCode.isBlank()) {
            throw new IllegalArgumentException("failureCode must not be blank");
        }
        return new MapsObservation(false, Map.of(), failureCode, message == null ? "" : message);
    }
}
