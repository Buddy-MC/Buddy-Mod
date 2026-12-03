# 石臼与榨汁机流程

## 石臼

1. 确认石臼为空。
2. 主手有效原料右键放入。
3. 普通右键 `processStored`。
4. 检查掉落/输入变化。
5. 需要退料时，空手潜行右键。

本回调不要求臼杵；不要因为没拿杵就判定不可用。

## 榨汁机

1. 确认 `hasInput=false`、`hasOutput=false`、`isWorking=false`。
2. 主手可用原料右键 `addInput`。
3. 空手普通右键 `startProcessing`。
4. 工作中不要投新料。
5. 完成后空手右键 `collectOutput`。
6. 空闲时潜行空手 `removeInput`。

## 核验

- 输入减少；
- `isWorking` 变化；
- 输出物品/掉落；
- 不要只看挥手或音效。
