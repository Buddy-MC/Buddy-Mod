package com.buddymc.maps.api;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 进程内的 Provider 注册表。
 *
 * <p>路由只按 Subject 找 Provider，不维护“当前机器”或“最后打开的菜单”。
 * 一个 Provider 可以支持多个 Subject；同一时间一个 Subject 只应由一个
 * Provider 负责。注册在启动期完成，读取可以在任意线程（Provider 自己保证
 * 只读快照的线程安全）。
 */
public final class MapsRegistry {

    private final CopyOnWriteArrayList<MapsProvider> providers = new CopyOnWriteArrayList<>();
    private final AtomicReference<List<MapsProvider>> snapshot = new AtomicReference<>(List.of());

    public void register(MapsProvider provider) {
        Objects.requireNonNull(provider, "provider");
        String id = requireId(provider.id());
        for (MapsProvider existing : providers) {
            if (existing.id().equals(id)) {
                throw new IllegalArgumentException("maps provider already registered: " + id);
            }
        }
        providers.add(provider);
        snapshot.set(List.copyOf(providers));
    }

    /** 当前 Provider 的不可变快照。 */
    public List<MapsProvider> providers() {
        return snapshot.get();
    }

    public Optional<MapsProvider> find(SubjectRef subject) {
        Objects.requireNonNull(subject, "subject");
        for (MapsProvider provider : providers) {
            if (provider.supports(subject)) {
                return Optional.of(provider);
            }
        }
        return Optional.empty();
    }

    /**
     * 观察一个 Subject。
     *
     * <p>没有 Provider 返回 {@code no_provider}；Provider 抛异常返回
     * {@code provider_failed}，不让异常穿过 Consumer 边界。
     */
    public MapsObservation observe(SubjectRef subject) {
        Optional<MapsProvider> found = find(subject);
        if (found.isEmpty()) {
            return MapsObservation.failed("no_provider", "no MAPS provider supports " + subject.shortName());
        }
        MapsProvider provider = found.get();
        try {
            return Objects.requireNonNull(provider.observe(subject), "provider returned null observation");
        } catch (RuntimeException failure) {
            return MapsObservation.failed("provider_failed",
                    provider.id() + " failed to observe " + subject.shortName() + ": " + failure.getMessage());
        }
    }

    private static String requireId(String id) {
        Objects.requireNonNull(id, "provider id");
        if (id.isBlank()) {
            throw new IllegalArgumentException("provider id must not be blank");
        }
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (!(c >= 'a' && c <= 'z') && !(c >= '0' && c <= '9') && c != '_' && c != '-' && c != '.') {
                throw new IllegalArgumentException("provider id must be lowercase letters, digits, '_', '-' or '.': " + id);
            }
        }
        return id;
    }
}
