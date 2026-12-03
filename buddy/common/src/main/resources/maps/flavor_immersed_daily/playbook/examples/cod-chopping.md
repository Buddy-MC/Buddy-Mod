# 示例：没有 Argo 时切鳕鱼

前置：Argo 未安装；砧板为空；主手/副手正确。

```text
observe: block=fidworkblock:choppingboard，输入为空
act: 主手 minecraft:cod 右键，等待输入显示
act: 主手 flavor_immersed_daily:kitchenknife 右键一次
verify: 附近出现 dicedfish 实体，或背包新增 dicedfish ×2
verify: 剩余 cod 数量减少
```

异常：若出现 stage 提示，说明实际存在 `choppingboard_mob` 定义；重新确认数据包/Argo 状态，不要强行覆盖定义。

不要因为右键 `SUCCESS` 就跳过 `verify`。
