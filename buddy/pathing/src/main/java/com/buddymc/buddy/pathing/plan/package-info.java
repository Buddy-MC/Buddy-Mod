/**
 * 第 1 层 规划:每种走法的前提与代价,以及它们读的成本模型。只读只读视图({@link com.buddymc.buddy.pathing.plan.WorldView})、
 * 第 0 层与成本模型,不接触实体与活世界;几何一律问第 0 层。
 *
 * <ul>
 *   <li>{@link com.buddymc.buddy.pathing.plan.Move} —— 一种走法的两个纯函数:前提({@link com.buddymc.buddy.pathing.plan.Premise},
 *       成立时交出 {@link com.buddymc.buddy.pathing.plan.Maneuver},含要做的 {@link com.buddymc.buddy.pathing.plan.Edit})与代价。
 *       全部走法在 {@link com.buddymc.buddy.pathing.plan.Moves};每种走法另有一个快判断({@link com.buddymc.buddy.pathing.plan.Move#quick}),
 *       只读节点四周的标志字({@link com.buddymc.buddy.pathing.plan.Quick}),断定得了就不建 {@code Maneuver};</li>
 *   <li>{@link com.buddymc.buddy.pathing.plan.Stance} —— 身体在节点上站着、攀着还是浮着;</li>
 *   <li>{@link com.buddymc.buddy.pathing.plan.CostModel} —— 物理代价({@link com.buddymc.buddy.pathing.plan.ActionCosts})、
 *       路线规格、许可、垫路料、身体快照、生物危险组合成的成本模型;挖与放的准入与定价只在这里;</li>
 *   <li>{@link com.buddymc.buddy.pathing.plan.DigRules}、{@link com.buddymc.buddy.pathing.plan.ToolChoice} —— 挖不挖得了、用哪件工具;
 *       挖多久是原版的公式,在 Buddy API 的 {@link com.buddymc.buddy.api.entity.DigTime};</li>
 *   <li>端口 {@link com.buddymc.buddy.pathing.plan.TerrainPolicy}、{@link com.buddymc.buddy.pathing.plan.Materials}、
 *       {@link com.buddymc.buddy.pathing.plan.Threats},与值对象 {@link com.buddymc.buddy.pathing.plan.BodySnapshot}:宿主交进来的事实。</li>
 * </ul>
 */
package com.buddymc.buddy.pathing.plan;
