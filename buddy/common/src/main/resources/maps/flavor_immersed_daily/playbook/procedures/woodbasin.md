# 木盆流程

## 先判状态

```text
butcherStorage 有内容 → 先右键 takeAll
watered            → 泡洗/脱毛
has_fruit          → 踩踏
空                  → 装水或放水果
```

## 屠宰产物

右键入口先取出储存；产物在盆上掉落。  
不要先装水/放水果，否则可能走另一分支。

## 装水/脱毛/泡洗

1. 空盆持 `tidywater` 右键装水。
2. 持 `chickenwithoutblood` 右键放入。
3. 下一次右键取脱毛鸡。
4. `basin_wash` 输入同理：放 input，下一次右键取 output/drops。

水桶不等价于 `tidywater`。

## 踩果酱

1. 空盆（无水无鸡）放匹配 `wood_basin` 配方的水果，接收整组。
2. 走到盆上方/跳落，触发踩踏。
3. 需要 5 次有效触发；冷却 8 tick；每 4 tick 扫描。
4. 完成后按水果数批量掉果酱。

## Neo 路由

空手玩家会走 `useWithoutItem`，而部分空手分支写在 `useItemOn` 并检查 `stack.isEmpty`。  
不要向 Agent 保证“空手潜行倒水/取物”一定可达；可用无副作用普通物品右键验证入口。
