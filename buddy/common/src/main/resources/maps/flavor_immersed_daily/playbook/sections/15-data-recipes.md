# 15. 数据包、配方与故障定位

## 资源路径

```text
Neo:  data/<namespace>/recipe/ , tags/item/
Forge: data/<namespace>/recipes/ , tags/items/
```

运行中以 `RecipeManager` 和注册表为最终依据。

## 厨具 cooking 配方

`type = fidworkblock:cooking`，`appliance` 标识设备，不是注册方块全 ID。

核心字段：

```text
ingredients / result / cookingTime
container / minHeat / mode / need_container
```

- Neo `result` 通常写 `id`，Forge 通常写 `item`；用本版本现有 JSON 和 serializer。
- `mode` 用于 dryer 的 `dry` / `oven`。
- `need_container` 用于坛子领取的容器条件；`container` ≠ `need_container`。

## 扩展目录

```text
data/<任意命名空间>/butchering/*.json
data/<任意命名空间>/choppingboard_mob/*.json
data/<任意命名空间>/basin_wash/*.json
```

不是普通 `recipe` 目录，不加 `recipes` 前缀；结构读取对应 `Definition.parse`。

挂钩内置掉落：

```text
data/flavor_immersed_daily/drop_tables/butcher/*.json
```

## 配方统计（Neo 主模组，源码快照）

```text
botanypots:block_derived_crop 66
botanypots:crop 4
botanypots:soil 1
flavor_immersed_daily:crop_conversion 79
flavor_immersed_daily:egg_breaking 33
flavor_immersed_daily:fridge_freezing 2
flavor_immersed_daily:fridge_tempering 1
minecraft:campfire_cooking 132
minecraft:crafting_shaped 118
minecraft:crafting_shapeless 372
minecraft:smelting 111
minecraft:smoking 81
```

厨具（Neo）：

```text
fidworkblock:cooking 398
minecraft:crafting_shaped 15
minecraft:crafting_shapeless 3
```

## 故障分类

- **没反应**：主副手、空手路由、潜行、命中部件、事件取消、客户端/服务端模组是否一致。
- **提示配方不对**：appliance、运行时 Tag 解析、原料组数、混料、mode、配方被第三方修改。
- **有动作无进度**：热源正下方 ID、区块加载、工作锁、油/水/容器、是否真正 `start` 成功。
- **物品消失**：先看地面实体/木盆存储/打包数据，勿立刻重复投料；记录输入输出、stage 和日志。
- **GUI 点错产物**：读当前 `matchingRecipes`，不缓存下标；两端源码/配方集合要一致。

## 诊断命令

- Neo `/fid_check_recipes`：权限 2，检查配方网络编码；不删除配方。
- `/fid_debug drop_fruits`：权限 2，会让附近 5 格果实掉落，会改变世界，不是只读探测。

模组没有“查看所有机器内部状态”的现成命令，需要 HUD、BE 或辅助模组适配。
