# 3. 绞肉机

方块 ID：

```text
NeoForge: fidworkblock:meatmincer
Forge:    fidworkblock:fid_meatmincer
```

配方 `appliance` 统一写 `meatmincer`，不要用方块 ID 推断 appliance。

## 操作

1. 空闲机器，手持配方原料右键放入。
2. 手持 `flavor_immersed_daily:mincer_cover` 右键装盖；匹配配方时可立即开工。
3. 已有盖子时，空手右键可检查配方并启动；工作中等服务端 tick。
4. 完成后普通空手右键领取输出，即使还盖着也可领。
5. 潜行优先开盖/解除密封，再按状态取盖或退输入。不要用潜行催促加工。

## 状态

读取：

```text
isWorking / isSealed / hasCover / hasOutput / checkRecipe
```

## 典型配方

```text
#fid:meat → meatpaste
```

原版牛、猪、羊、兔、鸡生肉已加入 `fid:meat`。还有果馅、蔬菜馅、核桃等配方，原料以运行时配方为准。

## 自动化边界

没有证据表明该设备暴露标准 `ItemHandler` capability；内部 `getInventory` 不是公开自动化注册。
