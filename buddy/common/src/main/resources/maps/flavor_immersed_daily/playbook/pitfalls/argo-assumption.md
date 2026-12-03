# 坑：假设 Argo 已安装

症状：按 Argo 的鱼屠宰/经济/林业流程操作，但父模组设备没有对应定义或入口。

原因：`flavor_immersed_daily_argo` 是可选模组；父模组不包含 Argo 全部内容。

修复：

1. 先检测 `flavor_immersed_daily_argo` 是否加载。
2. 未安装时，鳕鱼走普通 `#fid:fish → dicedfish ×2` 配方。
3. 自定义 `choppingboard_mob` 定义存在时优先，按定义的工具/阶段走。
4. 不要把 Argo 的刀名/鱼名映射强加到父模组。

置信度：high。
