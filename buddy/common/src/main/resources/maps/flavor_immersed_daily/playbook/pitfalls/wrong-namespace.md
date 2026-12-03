# 坑：把厨具当成主模组物品

症状：查找 `flavor_immersed_daily:pot`、`flavor_immersed_daily:choppingboard` 找不到。

原因：厨具在 `fidworkblock:*`，是主包内嵌子模组。

修复：

```text
主内容: flavor_immersed_daily:*
厨具:   fidworkblock:*
```

- 不要为了识别锅具重复安装另一份 `fidworkblock`。
- 配方 `appliance` 用 `pot`、`meatmincer` 等短名，不是方块全 ID。
- Neo 与 Forge 的绞肉机方块 ID 不同，但 appliance 都是 `meatmincer`。

置信度：high。
