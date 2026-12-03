# 银行卡 / ATM

id: proc:atm-card
stage: stage:economy

trigger:
  kind: menuButton
  target: menu
  side: server
player:
  type: ServerPlayer
  fake_player: limited
  requires_client: true
automation:
  menu: required
  inventory_capability: none
  server_thread: required
  tick_dependent: false
observe:
  success: [card_account_delta, card_items_delta, menu_message]
  failure: [not_owner, wrong_slot, menu_closed, insufficient_balance]
source:
  path: economy/AtmMenu.java
  methods: [clickMenuButton, deposit, withdraw, exchange, changeOwner, stillValid]
confidence: high

when:
- 手持银行卡右键空气，或对 ATM 右键
- 需要存取/兑换/改主人

preconditions:
- 卡面账户 CARD_ACCOUNT 与卡内纸币 CARD_ITEMS 是两套金额
- ATM 菜单按钮 id：0 存入；1/5/10/20/50/100 取出
- 菜单 0..8 是卡内纸币槽，9..35/36..44 是玩家背包/快捷栏

steps:
1. 需要 ATM 模式时，手持银行卡右键 ATM
2. 在菜单里放/取纸币或点按钮
3. 观察卡面账户、卡内纸币、提示消息
4. 改主人用 atm_set_owner；兑换用 atm_exchange

checks:
- 当前菜单是 AtmMenu
- 操作者是卡主（存取/改主人）
- 纸币槽只放 MoneyItem
- 取出的数量不超过余额和 64

failure:
- 只改 tooltip/客户端缓存 → 不会改服务端账户
- 卡内纸币不参与商店支付；支付用卡面账户
- 菜单关闭后继续发旧 containerId → 无效

notes: |
  银行卡 owner 是玩家名字字符串，不是 UUID；改名后的迁移未保证。
  这些是内部菜单/包行为，不是稳定外部 SDK；自动化应模拟合法玩家菜单操作。
