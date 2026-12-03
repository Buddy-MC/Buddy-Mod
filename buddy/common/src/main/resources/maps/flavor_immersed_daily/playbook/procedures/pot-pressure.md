# 煮锅/高压锅流程

## 前置

- 正下方热源 ID 在 `HeatingSupport.hasHeat` 白名单；
- 配方原料齐全；
- 容器槽需要时放入正确容器；
- 输出槽/背包有空间。

## 步骤

1. 空手打开菜单（`useWithoutItem`）。
2. 放入原料到槽 0..5；容器放槽 6。
3. 读取 `getPreviewStatus`：
   - `ready` → 可开始；
   - `no_recipe` → 原料/配方不符；
   - `missing_container` → 放容器；
   - `output_blocked` → 清输出；
   - `insufficient_heat` → 修热源；
   - `cooking` → 等。
4. 点击按钮 0 开始；或按需用 1/2 放入光标携带物。
5. 等待 tick；不要重复点开始。
6. 完成后从输出槽/掉落核验产物。

## 高压锅

槽位按自身 `ApplianceType` 与菜单构造读取，不复用煮锅槽号。

## 停止

按钮 3 停止。  
`startCooking=false` 时先查条件；无限重试不会改变状态。
