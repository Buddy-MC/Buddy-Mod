# 6. 煮锅、高压锅、烘干/烤箱 GUI

## 打开

`AbstractCookingBlock.useWithoutItem`：空手打开菜单。  
合法装入原料；有容器需求的配方也要放容器。

## Neo 菜单按钮

`CookingMenu.clickMenuButton`：

### Pot / Pressurecooker

```text
0 开始
1 放入光标携带整组
2 放入光标携带单个
3 停止
```

这里的“光标携带”是 `Menu.getCarried`，不是主手物品，不能混用。

### Dryer

```text
0 烘干模式
1 烤箱模式
2 光标整组投料
3 光标单个投料
```

Forge 读取同名方法再调用，不能把 Neo 消息格式套过去。

## Pot 槽位

```text
0..5 原料
6    容器
7    输出
```

不要把容器槽当食材。Pressurecooker 按自身 `ApplianceType` 和菜单构造读取，不复用煮锅槽号。

## Pot 状态

```text
getPreviewStatus / getPreviewResult / isCooking / canStartCooking
```

状态值：

```text
empty / no_recipe / missing_container / output_blocked / insufficient_heat / ready / cooking
```

`startCooking` 返回 false 时先查条件，不要无限重试。加工时输入/容器锁定。

## 热源

`HeatingSupport.hasHeat` 只检查正下方一格的方块 ID：

```text
fidworkblock:stove
fidworkblock:dryer
minecraft:magma_block
farm_and_charm:stove
farmersdelight:stove
kaleidoscope_cookery:stove
```

它不检查这些可选炉子的 `lit` 状态；不要自行假设火焰/熔炉都算。

## Dryer

切模式要匹配相应模式配方，不是换按钮文字就能加工同一套原料。
