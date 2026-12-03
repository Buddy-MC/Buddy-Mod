# 洒水壶

id: proc:watering-can
stage: stage:farm

trigger:
  kind: useOn
  target: block
  hand: either
  sneak: any
  cadence: 4
  event: PlayerInteractEvent.RightClickBlock@HIGH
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
  success: [water_damage_decreased, crop_bonemeal_effect, durability_delta]
  failure: [no_water, target_not_bonemealable, progress_reset]
source:
  path: item/WateringCanItem.java
  methods: [onCraftedBy, onRightClickBlock, charge, ripen, isWaterAt, canDraw, area]
confidence: high

when:
- 目标可骨粉或需要浇水
- 手持有水的洒水壶

preconditions:
- 水壶 damage=0 才算装满；合成默认 damage=maxDamage-1
- 目标变化或与上次右键间隔 >10 tick 会清零进度

steps:
1. 先对本格或点击面相邻格的 WATER 右键装水
2. 对目标持续重复右键，不要只点一次
3. 每次右键增加 4 进度；累计到 60 才 ripen
4. 观察水壶 damage、目标 age、粒子/声音

checks:
- 水壶不是空
- 进度累计到 60
- 目标真的生长/被骨粉

failure:
- 只调用一次 useOn 然后等 3 秒 → 不会完成
- 空水壶 → 不生效
- 目标不是可骨粉/作物 → 可能只有声音

notes: |
  这不是 Item.startUsingItem 的 60 tick 蓄力；它靠重复右键事件。
  客户端通常每 4 tick 重复，所以约 3 秒；自动化必须自己重复发事件，不能空等。
