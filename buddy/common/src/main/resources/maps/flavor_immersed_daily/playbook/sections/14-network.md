# 14. 网络配置入口

这些是**配置/表现入口**，不是通用机器控制接口。

## Neo 主模组

`network/ModPayloads.register`：协议 `registrar("1")`。

```text
fireworks_box_config  ColorfulFireworksBoxSyncPayload(BlockPos, CompoundTag) → 服务端 applyConfig
window_paper_config   WindowPaperSyncPayload(entityId, int[] pixelData)      → 对象是实体，不是方块
couplet_sync          CoupletSyncPayload(BlockPos, String[] lines, int color)
raddles_sync          RaddlesSyncPayload(BlockPos, String[] chars, String question, String answer)
raddles_answer        RaddlesAnswerPayload(BlockPos, String answer)          → 校验谜底/主人/领取
raddles_result        服务端回客户端结果，不是客户端授予奖励
```

## Forge 主模组

`ModMessages`：`SimpleChannel flavor_immersed_daily:main`，协议 `"1"`。  
消息类 encode/decode/handle，顺序注册 0..5；不兼容 Neo payload 字节。

## Neo 厨具

`ExampleMod.registerPayloads`：协议 `registrar("2")`。

```text
DishNamePayload       背包 slot + 名称/颜色/描述；服务端检查 DishItem 后写名称、说明、厨师名
DishOpenPayload       服务端 stopUsingItem，不是打开加工机器的万能消息
ChopsticksEatPayload  服务端到客户端的表现/状态通知，不是“给自己喂食”请求
```

字段上限与编码以各类 `STREAM_CODEC` 或 `encode/decode` 为准。  
外部软件没有协议适配时，应操作已有 GUI，不应伪造 custom payload。
