# 排错：有动作但没有进度

检查：

1. 热源：正下方一格是否在 `HeatingSupport.hasHeat` 白名单；不要假设火焰/熔炉都算。
2. 区块是否加载；加工是否真的 `start` 成功。
3. 工作锁：Pot 加工时输入/容器锁定。
4. 油/水/容器是否满足（炒锅、蒸笼、坛子、茶壶）。
5. `getPreviewStatus` / `isWorking` / `getProgress` 是否变化。
6. 是否有菜单按钮没点、`containerId` 变了。

不要重复点开始/翻炒；先读状态再决定。
