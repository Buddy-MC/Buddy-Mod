package com.buddymc.maps.api;

/**
 * 一个模组对 MAPS 暴露的只读观察能力。
 *
 * <p>第一版只做观察：先把“机器现在是什么状态”统一起来。动作、任务、事件
 * 在后续接口中加入，不要求 Provider 一次实现全部能力。
 *
 * <p>{@link #id()} 是 Provider 的稳定名字，例如 {@code farmersdelight}。
 * {@link #supports(SubjectRef)} 必须便宜、只读，不能查世界、开菜单或写数据；
 * 真正的状态读取放在 {@link #observe(SubjectRef)}。
 */
public interface MapsProvider {

    /** 稳定 id；建议与模组 id 一致。 */
    String id();

    /** 这个 Provider 是否认得该 Subject。只做轻量判断。 */
    boolean supports(SubjectRef subject);

    /** 读取只读快照。不得改世界、动身体、消耗物品。 */
    MapsObservation observe(SubjectRef subject);
}
