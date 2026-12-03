# 2. 砧板：切片、屠宰与包馅

方块：`fidworkblock:choppingboard`

## 普通切菜

1. 手持原料右键放入。
2. 换菜刀右键。
3. 在砧板附近收集掉落。

普通加工按次消耗输入；成组放入时，不要以为一次点击会加工整组。

## 刀具

当前普通 `isKnife` 接受：

- 本模组四把刀；
- `#farmersdelight:tools/knives`。

但自定义屠宰的 `toolMatches` 有独立约束，不能把 `isKnife` 当作全部流程白名单。

四把刀：

```text
flavor_immersed_daily:kitchenknife
flavor_immersed_daily:sharpknife
flavor_immersed_daily:wideedgedknife
flavor_immersed_daily:bonecutterknife
```

菜刀 ≠ 切割刀 ≠ 宽刃刀 ≠ 斩骨刀。大挂钩的内置屠宰明确检查具体物品 ID。

## 鱼类：Argo 未安装

父模组不自带 `choppingboard_mob` 鱼定义；鳕鱼走普通配方：

```text
#fid:fish → flavor_immersed_daily:dicedfish ×2
appliance = choppingboard
```

推荐 `kitchenknife`。`fid:fish` 当前含 cod、salmon、tropical_fish、pufferfish。

## 鱼类：Argo/数据包提供定义

`choppingboard_mob` 定义优先于普通配方。工具由定义的 `tool` 字段决定，不是“所有刀都一样”。  
每次切割检查动作栏阶段提示和 `getChopHits`；空掉落阶段本身不代表失败。

## 擀面杖

在砧板上右键，把可擀制面团/面皮原地换成后续形态，不是地面掉落。  
ID 映射由 `ROLLING_PIN_MAP` 决定；数量与输入形态以源码和当前物品为准。

## 包馅、月饼、粽子

砧板还有皮、馅料、模具、包裹分支。读取：

- `canWrap` / `wrap`；
- `addSkin` / `addFilling`；
- 模具分支。

不要把这些当普通“一原料”的 `CookingRecipe`。

## 取出

空手右键相关分支；皮/馅料/普通输入有优先顺序。  
持刀右键不是取出。

## 边界

前序补丁给空产物加了保护，但“输入减少”仍不能证明产物已进入玩家背包。
