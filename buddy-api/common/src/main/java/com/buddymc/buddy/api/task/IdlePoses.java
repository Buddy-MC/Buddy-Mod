package com.buddymc.buddy.api.task;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

/**
 * 空闲姿态登记口（{@link TaskSelector} 的第 4 层）：内容包（Buddy、第三方）把自己的姿态工厂注册进来，
 * 每个 {@link CompanionBrain} 实例化一份。与 {@link BrainChains} 同一约定：
 *
 * <ul>
 *   <li>只在该层没有反射/同步动作/当前任务时才会被选中——“连身体都不算真正占用”；</li>
 *   <li>工厂无参，返回 {@link Task}；姿态必须永远返回 {@link TaskState#RUNNING}（常驻），
 *       被抢占时由调度器调 {@link Task#stop}；</li>
 *   <li>{@code order} 小者先。内置的 {@code SpeakingLookChain} 固定排在所有注册姿态之前。</li>
 * </ul>
 *
 * <p>Init-time only（和 ToolRegistry/BrainChains 同一约定）：注册发生在 mod init，Brain 构造在服务器 tick，
 * 没有并发窗口。
 */
public final class IdlePoses {

    private record Entry(int order, Supplier<Task> factory) {}

    private static final List<Entry> ENTRIES = new ArrayList<>();

    private IdlePoses() {}

    /** 注册一个空闲姿态工厂。{@code order} 小者先。 */
    public static synchronized void register(int order, Supplier<Task> factory) {
        ENTRIES.add(new Entry(order, factory));
    }

    /** 为一个新 Brain 实例化全部注册姿态（按 order 排序）。 */
    static synchronized List<Task> build() {
        List<Task> out = new ArrayList<>();
        ENTRIES.stream()
                .sorted(Comparator.comparingInt(Entry::order))
                .forEach(e -> out.add(e.factory().get()));
        return out;
    }

    public static synchronized int size() {
        return ENTRIES.size();
    }
}
