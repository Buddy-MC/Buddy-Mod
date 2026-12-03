# 12.1 特种植株：葡萄架、香蕉、桂皮

## TrellisBlock

- `distance=0` 的作物架持已注册种子右键变对应 `GrapeBlock` stage0；
- 持同类架子，`distance<2` 可向上叠；
- `distance=2/3` 点水平面可向相邻空间横向延伸。

## GrapeBlock

- `stage4` 成熟；
- 持物右键收获退回 stage2；
- 持架子点侧面优先尝试扩展。

Neo 该类未见 `useWithoutItem` 覆盖，不能泛化成“所有葡萄空手都能采”；走已确认持物入口。

## RawBananaBlock

- `age=1` 持物右键收果并退回 age0；
- 破坏进度只在主/副手有原版剪刀时放行；
- 与普通成熟作物 age 重置规则不同，不能用固定收割脚本处理。

## CinnamonWoodBlock

- `ripe=true` 右键掉桂皮并置 false；
- 未熟骨粉 `performBonemeal` 置 `ripe=true`。

## 蘑菇/原木

`FIDLogMushroomBlock` 有独立 `useWithoutItem` 和骨粉分支；按具体方块读取，不要套用作物收获。

## 建议

特殊植株每次只做一个动作，等待服务端状态；先读方块状态/阶段，再决定工具。
