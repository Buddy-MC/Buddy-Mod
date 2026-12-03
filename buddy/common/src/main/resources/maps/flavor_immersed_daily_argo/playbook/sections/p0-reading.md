# 阅读约定与证据等级

id: guide:p0-reading
kind: guide-section
priority: P0
stage: stage:first-day
source: guide:line 257-265
confidence: medium
covered_by: 
notes: |
  Source-scan guide section. This is reference text, not a tested runtime API.
  Keep the player/action/observation details in this section when following it.

## Guide section

【阅读约定】
1. 下文简称 NS=flavor_immersed_daily_argo。id 写 NS:xxx 时实际完整注册名为 flavor_immersed_daily_argo:xxx；父模组命名空间为 flavor_immersed_daily，工作方块子模组为 fidworkblock。
2. 源码根 R=flavor_immersed_daily_argo_1.21.1neoforge/src/main/java/com/flavor_immersed_daily_argo/。每节所列相对路径均接在 R 后，资源路径另行完整列出。
3. 菜单“槽位编号”与玩家 Inventory 编号不是一回事；Menu index 是该菜单 addSlot 顺序；背包索引0..8快捷栏、9..35主背包、40副手。
4. tick=游戏逻辑刻，正常20tick/秒；依赖实际服务端tick和区块加载，不是现实时间保证。
5. 本文记录实际入口及校验，不把注释/tooltip当实现。例如水质药剂实际 use 空气即生效于自己最近网点，不检查准星命中水。
6. 本模组这些 Java 类和自定义 packet 是内部实现，不是稳定公开 API。辅助模组优先模拟合法玩家交互/原版容器菜单协议，不依赖反射调用内部类，不伪造包绕过权限。界面像素不是语义 API，应读取当前 containerId、槽位与服务器同步结果。
7. 父模组木盆缫丝等明确是可选联动；无父模组或 id/属性不匹配则不生效。本文不负责农牧渔的养殖/钓鱼流程。
