# 绞肉机流程

目标：把 `#fid:meat` 等原料加工成肉馅/馅料。

## 前置

- 方块 ID 按版本：Neo `fidworkblock:meatmincer`；Forge `fidworkblock:fid_meatmincer`；
- 配方 `appliance=meatmincer`；
- 有 `mincer_cover`；
- 输出空间/背包有余量。

## 步骤

1. 确认 `isWorking=false`、`hasOutput=false`。
2. 主手原料右键放入。
3. 主手 `mincer_cover` 右键装盖。
4. 若匹配配方，机器可立即开工；否则读 `checkRecipe` 并修正。
5. 工作中等待服务端 tick；不要潜行催促。
6. 完成后普通空手右键领取。
7. 核验输出物品 ID/数量；若还盖着也可领取。

## 潜行

潜行优先开盖/解除密封；加工中使用潜行可能打断流程。  
需要取盖/退输入时，先确认 `isWorking=false`。

## 边界

没有标准 `ItemHandler` 证据；不要用漏斗/管道假设自动化。
