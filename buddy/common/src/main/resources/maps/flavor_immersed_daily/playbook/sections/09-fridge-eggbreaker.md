# 10. 冰箱与打蛋机

## 冰箱 `flavor_immersed_daily:fridge`

- 正常放置需要上方空位；`upper` 点击会重定向到 `lower` 实体。
- Neo 空手右键开 GUI。
- 槽位：

```text
0..26 储物
27    变温输入
28    变温输出
29    冷冻输入
30    冷冻输出
```

完成配方后从对应输出取物。Shift 快速移动优先储物区；想加工时直接放专门输入槽。  
该类 `implements Container`，可被适当的原版容器逻辑访问，但未发现通用 `ItemHandler` 注册。  
上下两半不要各建独立库存，也不要直接删其中一半来“收回机器”。

## 打蛋机 `flavor_immersed_daily:eggbreakingmachine`

- 空闲 `stage=0`；Neo 空手右键开 3×3 菜单，按配方放料。
- `getMatchingRecipes` 选择目标产物；当前两版按配方 ID 排序。
- 按钮编号 = 当前匹配列表下标，不是固定“0=面团、1=面剂子”。
- 输入改变后必须重读列表并重新选择。
- 点击后服务端会重算配方、`countCompleteSets`、`consumeSets`、`startProcessing` 并关闭窗口。
- 会一次处理可凑出的全部组数；要控量就只放所需数量。
- 工作 `stage=1`，读取 `getProgress/getTotalTime`；完成 stage 回 0，结果在机器上方生成 `ItemEntity`。

不要等不存在的 GUI 输出槽；也不要加工中反复重发选择包，或把配方下标缓存到下次开窗。
