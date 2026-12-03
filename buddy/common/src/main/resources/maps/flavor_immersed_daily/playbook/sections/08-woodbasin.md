# 9. 木盆：收集、泡洗、踩果酱

方块：`flavor_immersed_daily:woodbasin`

三种行为优先级不同：

## A. 已存屠宰产物 `hasStorage`

右键入口会先 `takeAll`，产物在盆上掉落。

## B. 装水/泡洗

- 空盆用 `tidywater` 装水（水桶不等价）。
- 有水时放 `chickenwithoutblood`，下一次右键取脱毛鸡。
- 或放 `basin_wash` 定义的 input，下一次右键输出定义的 output/drops。

## C. 踩果酱

- 无水无鸡的空盆放匹配 `wood_basin` 配方的水果：接收手里整组。
- 到盆上方走动/跳落进行踩踏：
  - 需 5 次有效触发；
  - 冷却 8 tick；
  - 每 4 tick 扫描；
  - 进入上方空间、落地或移动判定满足才累计。
- 完成按水果数批量掉果酱。

不是在盆旁挥手。

## 状态

```text
watered / has_chicken / has_fruit
fruitItemId / fruitCount / stompCount / butcherStorage / washStack
```

## Neo 路由限制

该类当前仅实现 `useItemOn`；“空手潜行倒水”代码在此方法并检查 `stack.isEmpty`。  
实际玩家空手会走 `useWithoutItem`，因此不能当成已确认可达的动作。  
取存储/泡洗物当前也在持物入口；可用无副作用普通物品右键验证，别用要消耗的下一份鸡作探测。  
Forge 同类统一 `use` 入口，与 Neo 路由不同。
