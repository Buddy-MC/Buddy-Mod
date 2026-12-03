# 示例：洒水壶只点一次（失败）

id: example:watering-can.timing.failure
procedure: proc:watering-can
outcome: failure

scenario:
玩家拿着满水洒水壶，对一株作物右键一次，然后等待 3 秒。

actions:
- 右键一次
- 等待

observations:
- 水壶 damage 不变或只变化一次
- 作物没有生长
- 没有达到 60 进度

why:
洒水壶需要重复右键事件累计 4 进度 × 15 次；单次 useOn 不会启动 60 tick 蓄力。

failure_example:
- 把它当成 Item.startUsingItem 长按物品
- 没有检查目标是否变化/间隔是否超过 10 tick
