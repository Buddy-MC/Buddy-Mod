# 镰刀收割

id: proc:sickle-harvest
stage: stage:farm

trigger:
  kind: useOn
  target: block
  hand: either
  sneak: any
  event: PlayerInteractEvent.RightClickBlock@HIGH
  side: server
player:
  type: Player
  fake_player: untested
automation:
  menu: none
  inventory_capability: none
  server_thread: required
  tick_dependent: false
observe:
  success: [crop_age_reset, drops_or_inventory_delta, durability_minus_one]
  failure: [PASS, no_drops, no_durability_change]
source:
  path: item/SickleItem.java
  methods: [onRightClickBlock, useOn, isMatureCrop, harvest, harvestDrops, replantedState]
confidence: high

when:
- 目标方块已成熟
- 手持镰刀

preconditions:
- 目标是 CropBlock.isMaxAge，或有 age 且到最大、且是 BushBlock/含 WATERLOGGED 的作物
- 啤酒花等特殊作物按自己的 harvestDrops/replantedState

steps:
1. 走到成熟作物旁
2. 持镰刀右键成熟作物
3. 如果点中心不可达，再试邻近方块（useOn 兜底）
4. 观察掉落、作物 age、工具耐久

checks:
- 作物回到幼苗/阶段 2（特殊作物）
- 有掉落或背包变化
- 耐久 -1

failure:
- 中心/3×3 内没有成熟目标 → PASS
- 第三方 stage-only 爬架 → 不支持
- 右键空气没有这个入口

notes: |
  普通作物走 Block.getDrops，并传入玩家/工具，时运可生效；不要每次直接 destroyBlock。
  啤酒花只收作物不收架体，收后 stage=2。
