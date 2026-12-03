# 洒水壶不生长

symptom:
- 对作物浇水后没有变化

possible causes:
- 只右键了一次
- 目标变化/间隔 >10 tick，进度清零
- 水壶 damage >1，水不够
- 目标不可骨粉/已成熟

how to verify:
- 检查水壶 damage
- 连续右键并观察进度
- 确认目标 isValidBonemealTarget
- 检查服务端是否收到重复交互事件

fix:
- 对同一目标持续右键
- 先装水
- 换可骨粉目标

prevent:
- 不要把洒水壶当成长按物品
