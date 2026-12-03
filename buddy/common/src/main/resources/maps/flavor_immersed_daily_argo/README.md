# 东篱南山居 / Flavor Immersed Daily Argo — 全量内容迁移

> 父模组包在 [`../flavor-immersed-daily/`](../flavor-immersed-daily/)；Argo 是可选项，不替代父模组的厨具/烹饪知识。

这份示例把 2026-11-27 的源码扫描指南按 MAPS 结构完整落盘，并按可玩性优先级排布：

```text
P0  操作规则、农牧业、动物
P1  渔业、兽医/屠宰、经济
P2  林业、昆虫/纺织、载具、兼容/数据入口
```

## 覆盖量

```text
56 个 guide section
484 items
 62 blocks
 60 entities
 11 menus
 17 data components
  3 attachments
 16 data pack 目录
156 个源码方法候选
```

## 文件

```text
flavor-immersed-daily-argo/
├── modcard.json
├── coverage.md                    ← guide section → 文件映射
├── knowledge/
│   ├── facts.json                 ← 关键事实
│   ├── occurrence.json            ← 指南没有分布数据，留空
│   ├── registry.json              ← 附录全部注册 ID
│   └── methods.json               ← 附录源码方法候选
├── playbook/
│   ├── manifest.json              ← 逻辑树索引，带 priority/stage
│   ├── entry.md
│   ├── progression/
│   ├── sections/                  ← 指南每个 section 的完整文本
│   ├── procedures/                ← 6 个深挖 procedure
│   ├── examples/
│   ├── pitfalls/
│   └── troubleshooting/
└── api/
    └── manifest.json              ← 可选 Part II 示例，不是前提
```

## 读法

1. 先读 `entry.md`；
2. 按 `manifest.json` 的 `priority` 选；
3. 农牧业优先看 `procedures/` 的深挖条目，其他系统先看 `sections/`；
4. 需要 ID/源码位置时查 `knowledge/registry.json` / `methods.json`；
5. 需要字段设计参考时看 `coverage.md` 和 README 的缺口列表。

## 这不是实机测试

- 内容来自源码扫描指南，不是已验收的公开 API；
- `confidence` 多数是 medium；
- `occurrence` 为空：指南没有给群系/Y/结构分布；
- 配方只引用 recipe provider/JEI，不在 MAPS 复制；
- 钓鱼战斗、无人机、菜单等仍需要客户端或菜单适配；
- Part II API 是可选示例，不是这个模组的义务。

## 这次迁移暴露并补上的字段

- `trigger`：use/useOn/interact/attack/menuButton/tick/packet，主副手、潜行、长按、重复事件、事件阶段、side；
- `player`：Player/ServerPlayer、fake_player、requires_client；
- `automation`：menu、inventory_capability、server_thread、tick_dependent；
- `observe`：success/failure 信号；
- `menu`：slots/buttons；
- `compat`：requires/bridges/versions；
- `data`：数据包路径/reload；
- `source`/`confidence`/`notes`。

规范位置：

- `spec/playbook.md` 8.1 / 8.2
- `spec/playability.md` 4.4
- `spec/overlay.md`
