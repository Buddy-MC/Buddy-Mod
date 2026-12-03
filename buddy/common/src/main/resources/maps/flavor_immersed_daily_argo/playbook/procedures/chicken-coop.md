# 鸡窝

id: proc:chicken-coop
stage: stage:animals

trigger:
  kind: useWithoutItem
  target: block
  hand: either
  sneak: any
  side: server
player:
  type: ServerPlayer
  fake_player: limited
  requires_client: true
automation:
  menu: required
  inventory_capability: none
  server_thread: required
  tick_dependent: true
observe:
  success: [menu_opened, slot_0_contains_mapped_egg, hatch_progress, baby_entity_spawned]
  failure: [menu_not_opened, egg_not_mapped, slot_full, no_server_tick]
source:
  path: herding/ChickenCoopBlock.java
  methods: [useWithoutItem, tick, collectNearbyEggs, insert, tickHatching, hatch, tickPerch]
confidence: medium

when:
- 目标鸡窝已放置
- 玩家空手右键打开菜单

preconditions:
- 菜单要求 ServerPlayer；纯假玩家没有真实客户端 GUI
- 槽 0=孵化，1..9=3×3 收集
- 槽 0 只接受 CoopEggs.entityFor 非 null 的蛋

steps:
1. 空手右键鸡窝打开菜单
2. 把要孵化的蛋放槽 0；不想孵化的放 1..9
3. 等待服务端 tick；孵化 1200..2399 tick
4. 观察槽 0 消耗、幼体实体、收集槽

checks:
- 菜单 containerId 有效
- 槽 0 的蛋有实体映射
- 区块持续 tick
- 孵化后幼体是 AgeableMob 幼体

failure:
- 用 shift 盲放蛋 → 可能先尝试孵化
- 假玩家没有客户端 GUI → 需要菜单适配
- 区块不 tick → 不孵化

notes: |
  鸡窝不会自动把地上蛋搬进槽 0；自动收集只进 1..9。
  本模组禽蛋投掷只碎裂，不随机出动物。
