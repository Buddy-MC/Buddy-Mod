# 南山钓竿

id: proc:fishing-rod
stage: stage:fishing

trigger:
  kind: use
  target: air
  hand: either
  sneak: any
  side: both
player:
  type: ServerPlayer
  fake_player: unsupported
  requires_client: true
automation:
  menu: none
  inventory_capability: none
  server_thread: required
  tick_dependent: true
observe:
  success: [hook_created, fight_progress, catch_entity_or_item]
  failure: [no_bite, fight_lost, wrong_hand, client_input_missing]
source:
  path: fishing/ModFishingHook.java
  methods: [handleRightClick, tryStartFight, selectTarget, tickFight, giveCatch]
confidence: medium

when:
- 手持南山钓竿
- 在水域附近

preconditions:
- 右键空气抛竿
- 真咬钩后进入战斗
- 战斗进度依赖客户端发送的 correct 输入

steps:
1. 持竿右键空气抛钩
2. 等咬钩；不要每 tick 连点
3. 咬钩后按客户端战斗输入（镜头/方向）
4. 观察战斗进度、断线/超时、产物

checks:
- 钩实体存在
- 咬钩/战斗状态
- 服务端 catch 结果
- 主手/副手竿的耐久

failure:
- 只放服务器假玩家抛钩，不实现客户端输入 → 不会自动完成
- 未咬钩右键 → 收空钩
- 鱼种/水域不匹配 → 丢钩

notes: |
  竿架 rod_pod 也只解决“自动等待咬钩”，不能替代客户端战斗输入。
  产物可能进鱼护/鱼箱/背包/掉落，取决于拿网和附近容器。
