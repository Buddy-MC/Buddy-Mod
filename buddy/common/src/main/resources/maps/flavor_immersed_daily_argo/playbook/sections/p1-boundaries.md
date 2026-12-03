# 给辅助模组的假玩家与能力边界

id: guide:p1-boundaries
kind: guide-section
priority: P0
stage: stage:first-day
source: guide:line 198-205
confidence: medium
covered_by:

notes: |
  Source-scan guide section. This is reference text, not a tested runtime API.

## Guide section

四、给辅助模组的能力与假玩家边界摘要
----------------------------------
- 已扫描本1.21 Java能力调用与注册关键字：UAV能向外部容器查询Capabilities.ItemHandler.BLOCK；这不意味着鸡窝、食槽、钓鱼箱等自身注册该能力。上述BE多数仅暴露getInventory()→SimpleContainer，自己并未implements Container/WorldlyContainer，未找到RegisterCapabilities提供者。因此漏斗/管道支持标记为“未提供/未证实”，不得编造成上下左右侧规则。
- 方块GUI通常要求ServerPlayer；无客户端的FakePlayer即便继承ServerPlayer也不能自行完成按钮/slot交互，必须显式菜单/库存集成。
- 本片段工具交互普遍没有FakePlayer instanceof禁用；能否自动化仍受Player非null、mayInteract/mayUseItemAt、手持、区块tick、平台事件派发及客户端战斗输入约束。不能把“未排除FakePlayer”写成“完全支持假玩家”。
- 单次右键、持续右键、破坏方块、使用物品、实体交互是不同入口。特别是洒水壶要重复事件、水产饲料要use空气、手喂要interactLivingEntity、砧板要RightClickBlock事件、鱼抄网取鱼要对实体，无法相互替代。
- 只读核对后需要实际运行者检查目标保护插件、事件取消、可选父模组版本、客户端输入与服务端库存结果；本片段不声称MC实测通过。
