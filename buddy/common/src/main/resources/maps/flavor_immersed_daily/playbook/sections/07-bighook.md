# 8. 大挂钩：内置屠宰与抓取

方块：`flavor_immersed_daily:bighook`

放置：挂钩上方方块底面必须可支撑；玩家放置会注册朝向/可选抓取转移。

## 内置屠宰

空挂钩持以下物品右键挂上，进入 `stage1`：

```text
deadcattle / deadsheep / deadpig / deadchicken
```

### 牛、猪、羊

```text
宽刃刀 → 切割刀 → 斩骨刀 → 切割刀 → 切割刀
```

每次按 stage 推进并结算掉落。  
菜刀不等于切割刀；挂钩明确检查物品 ID，不用砧板通用 `isKnife`。

### 鸡

1. 宽刃刀放血；
2. stage2 右键取 `chickenwithoutblood`；
3. 去木盆脱毛得 `chickenwithoutfeather`；
4. 将脱毛鸡挂回进入 stage5；
5. 切割刀处理 stage5、stage6。

## 自定义定义

`butchering` 定义优先按定义推进；空手阶段不是“没有工具配置所以坏了”。

## 木盆收集

旁边/下方木盆可参与收集；具体收集位置由挂钩 `spawnDrops` 定位，产物可能不在地上。

## 抓活体

开关 `Config.bighookCarryEnabled` 启用时，持挂钩攻击生物触发 `AttackEntityEvent`。

目标必须：

- 活着；
- 不是自己；
- 不是乘客；
- 没被抓；
- 不是龙/凋灵、Monster、愤怒中立怪；
- 当前生命小于抓取者当前生命；
- 一次只能抓一个。

成功会取消这次攻击，标记 `fid_carry_mode` / `fid_carrier`；没扣血不代表攻击失效。  
启用潜行逃脱时，抓取者或被抓玩家潜行会放下；手不再持挂钩也释放。  
已挂住活体的挂钩右键优先释放活体，不会开始尸体屠宰。
