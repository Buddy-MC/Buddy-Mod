# 4. 石臼与榨汁机

## 石臼 `fidworkblock:mortar`

1. 空石臼持有效配方原料右键放入。
2. 非空后普通右键 `processStored`。
3. 空手潜行右键退还存放物。

检查掉落/输入变化；本回调不要求手持臼杵。

## 榨汁机 `fidworkblock:squeezingmachine`

1. 无输入、无输出时，手持可用原料右键 `addInput`。
2. 空手普通右键 `startProcessing`。
3. 工作中不接新输入。
4. 完成后空手右键 `collectOutput`。
5. 空闲潜行空手 `removeInput`。

实体状态：`isWorking / hasInput / hasOutput`。

## 停止条件

- 原料不匹配：不要反复右键；
- 工作中：等 tick，不要重复 `startProcessing`；
- 输出空间/背包不足：先清理再领取。
