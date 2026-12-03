# 鸡窝不孵化

symptom:
- 蛋放进槽 0 后没有幼体

possible causes:
- 蛋没有实体映射（CoopEggs.entityFor == null）
- 区块没有服务端 tick
- 菜单/槽位没真正写入 BE
- 放错到收集槽

how to verify:
- 检查槽 0 内容和蛋类型
- 检查区块是否加载/运行
- 检查菜单 containerId 和槽号
- 检查孵化倒计时

fix:
- 换可映射的蛋
- 保持区块加载
- 用正确菜单/槽位
- 等待 1200..2399 tick

prevent:
- 不要把 SpawnEggItem 当孵化蛋
- 不要 shift 盲放
