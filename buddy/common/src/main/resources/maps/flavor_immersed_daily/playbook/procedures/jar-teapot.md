# 坛子与茶壶流程

## 坛子

1. 确认 `sealed=false`、`isWorking=false`。
2. 主手材料逐次右键投料；每份一次。
3. 空手普通右键 `checkRecipe`。
4. 匹配后 `seal` 并开工；不匹配则读提示，不要乱加料。
5. 完成后：
   - 无 `need_container`：普通空手领取；
   - 有 `need_container`：持指定物品/`#tag` 右键领取；
   - 密封着也支持正确容器取成品。
6. 需要中断/退料：`sealed` 时潜行右键开盖，再潜行空手退最后输入。

## 茶壶

1. 确认未密封、空闲。
2. 逐次投料；不需要茶壶盖。
3. 空手普通右键：`checkRecipe` + `isHeated` 通过才 seal。
4. 完成后按状态开盖，再空手领取。
5. 空闲未密封潜行空手退最后一份输入。

## 共同核验

- `getInventory` 输入变化；
- `isWorking` / `hasOutput`；
- 成品 ID/数量；
- 容器是否被正确消耗/返还。
