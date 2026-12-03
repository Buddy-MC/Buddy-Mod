# 大挂钩流程

## 挂尸体

1. 确认挂钩为空、上方支撑合法。
2. 主手持 `deadcattle/deadsheep/deadpig/deadchicken` 右键。
3. 进入 stage1；读方块状态。

## 牛/猪/羊

按顺序：

```text
wideedgedknife → sharpknife → bonecutterknife → sharpknife → sharpknife
```

每刀等同步，读 stage 与掉落。

## 鸡

1. `wideedgedknife` 放血；
2. stage2 右键取 `chickenwithoutblood`；
3. 木盆脱毛得 `chickenwithoutfeather`；
4. 挂回进 stage5；
5. `sharpknife` 处理 stage5、stage6。

## 自定义 butchering

读定义的工具和阶段；定义优先，空手阶段不等于坏掉。

## 抓活体

1. 确认 `bighookCarryEnabled=true`。
2. 持挂钩攻击合法目标。
3. 成功会取消攻击并标记 carry；没扣血不是失败。
4. 潜行/放下挂钩释放。
5. 挂钩上已有活体时，右键优先释放，不会开始屠宰。

## 收集

检查挂钩旁/下方木盆和 `spawnDrops` 位置；产物不一定在脚下。
