# 16. 下游 Agent 任务模板

```text
你正在控制 Minecraft 玩家。

先检测：
- Minecraft / 加载器版本；
- flavor_immersed_daily 是否加载；
- fidworkblock 是否随主模组加载；
- Argo 是否加载（不要假设）。

任务对象用注册 ID，不用中文名。
所有物品数量、槽号、当前 stage 与完成条件必须显式记录。

每次只执行一个操作，等待同步。
状态不匹配时停止重发，输出：
  期待状态 / 实际状态 / 最后动作 / 输入输出差量。

做菜任务优先按当前配方 GUI 读取具体原料，
不要把相似中文物品（面团、面剂子、生面饼）互换。

不可因为 SUCCESS 或音效就宣称成功。
最终用实际输出 ID、数量、数据与位置核验。

没有本指南已确认操作的项目，从附录类方法继续读代码，
不能自行发明触发条件。
```

## 输出格式

```yaml
task: ...
mods:
  flavor_immersed_daily: ...
  fidworkblock: ...
  argo: absent|present
version: ...
target: ...
preconditions: [...]
steps:
  - action: ...
    expected: ...
    observed: ...
  - ...
result: pass|fail|blocked
evidence:
  inventory_delta: ...
  drops: ...
  block_state: ...
  progress: ...
uncertainty: [...]
```
