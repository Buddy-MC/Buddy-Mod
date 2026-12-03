# 排错：物品消失

先不要重复投料。

检查：

- 设备附近 `ItemEntity`；
- 木盆 `butcherStorage` / 泡洗物；
- 蒸笼各层的打包数据；
- 筷子夹起状态 `ChopsticksHeld`；
- 程序菜/带馅物品的 `CUSTOM_DATA`（Neo）或 tag（Forge）；
- 机器输出槽/菜单是否被关闭。

记录：

```text
输入 ID/数量
输出 ID/数量/位置
方块状态/stage
最后动作与时间
```

若输入减少但没有合法产物，按“失败”处理，不要用下一份原料探测。
