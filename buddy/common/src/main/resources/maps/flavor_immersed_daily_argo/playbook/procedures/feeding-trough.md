# 牧场食槽

id: proc:feeding-trough
stage: stage:animals

trigger:
  kind: useOn
  target: block
  hand: either
  sneak: any
  side: server
player:
  type: Player
  fake_player: untested
automation:
  menu: none
  inventory_capability: none
  server_thread: required
  tick_dependent: true
observe:
  success: [trough_slot_delta, animal_satiety_or_thirst, animal_walks_to_trough]
  failure: [SLOT_REJECTED, random_tick_not_run, path_failed]
source:
  path: herding/FeedingTroughBlock.java
  methods: [contentFor, useItemOn, useWithoutItem, randomTick]
confidence: medium

when:
- 附近有已追踪动物需要进食/饮水
- 手里有认可饲料或纯净水

preconditions:
- 食槽只有 1 个内部槽 index 0
- 不能同时放食物和水
- 方块 randomTick 才会扫描周围 ±16/±8

steps:
1. 持认可饲料或纯净水右键食槽插入
2. 等待方块 randomTick 选中最近需要者
3. 观察动物是否走向食槽、槽内数量、动物状态
4. 空手右键取回

checks:
- 槽内物品数量变化
- 动物实际走到 1.5 格内并进食
- 每口消耗 1，回补 satiety/thirst

failure:
- 刚放槽 1 秒就判失效 → randomTick 还没跑到
- 用漏斗/管道塞 → 没有已证实 ItemHandler
- 认为槽里必须该物种对应饲料 → 不是硬条件

notes: |
  getInventory() 返回 SimpleContainer，不等于已注册 ItemHandler.BLOCK。
  辅助模组要专用适配并 setChanged；普通玩家用右键即可。
