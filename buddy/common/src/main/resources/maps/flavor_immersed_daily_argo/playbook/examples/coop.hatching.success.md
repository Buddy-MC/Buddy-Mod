# 示例：鸡窝孵化（成功）

id: example:coop.hatching.success
procedure: proc:chicken-coop
outcome: success

scenario:
空手右键鸡窝打开菜单；把可映射的蛋放入槽 0；区块持续 tick。

actions:
1. 打开菜单
2. 放蛋到槽 0
3. 等待 1200..2399 tick
4. 观察幼体

observations:
- 槽 0 的蛋减少 1
- 幼体实体出现在鸡窝附近
- 收集槽不受影响

why:
槽 0 只接受 CoopEggs.entityFor 非 null 的蛋；孵化是服务端 tick 过程。
