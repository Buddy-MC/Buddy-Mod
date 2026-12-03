# 指南目的、证据等级与快速目录

id: guide:p0-overview
kind: guide-section
priority: P0
stage: stage:first-day
source: guide:line 5-19
confidence: medium
covered_by:

notes: |
  Source-scan guide section. This is reference text, not a tested runtime API.

## Guide section

【使用目的与证据等级】
本文件给能操纵Minecraft客户端的agent、假玩家自动化作者、辅助模组开发者使用。
以本工作区当前1.21.1 NeoForge源码为主，核对1.20.1 Forge的适配差异。
这是源码扫描指南，不是已完成实机测试的公开API说明；不保证任意服务端插件、领地保护、父模组版本都允许同样行为。
模组ID：flavor_immersed_daily_argo。下文只写短ID时，默认加此前缀；minecraft、flavor_immersed_daily、fidworkblock另标。
本模组 != 父模组“烟火凡人心”。父模组砧板、木盆等功能依赖对应模组实际安装。
文中源码短路径相对 src/main/java/com/flavor_immersed_daily_argo/；附录给注册项/候选触发方法的完整位置。
“源码确认”=读取当前方法能确定条件；“需实测”=真实网络、客户端预测、能力适配或假玩家环境未验证。

【快速检索目录】
第一部分：农牧渔——作物/水壶/管网、饲料/食槽/鸡窝/兽医工具、麻袋/产物/收购条件、钓竿/改装/竿架、渔网/抄网/鱼护/展示板。
第二部分：经济林业纺织——银行卡/ATM、商店/行情/收购箱、顾客/骑手/手机配送、林业注册/清除/排涝/水质、昆虫箱、木盆缫丝/缝纫。
第三部分：载具与集成——无人机/范围模块/附身/运输、手推车/收割机、稻草人/毒饵站、常见失败、1.20/1.21 API差异与数据驱动扩展。
附录：注册ID（附中文名称）、事件/右键/长按/tick/菜单方法、源码路径和行号。
读法：先查目标玩法正文，再查ID和源码；附录仅导航，不可单凭同名方法判定用途。
