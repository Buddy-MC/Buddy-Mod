# 13. 给辅助模组开发者：接口和自动化边界

没有统一的 `fid:interact` 命令、HTTP 接口或全设备通用 RPC。  
不能凭空发送自造 JSON 动作给服务器。

## 可用接入层

1. **正常玩家输入 / 现有 Menu**：适合客户端 Agent。
2. **标准 `Container` / `WorldlyContainer` / 已注册 `ItemHandler`**：适合服务端自动化。
3. **绑定特定版本的内部 Java 类方法**：需要自行检测模组存在、运行线程、库存及同步，属于内部 API。

## 已确认的 capability

Neo 厨具 `ExampleMod` 构造器给 `ModBlockEntities.POT` 注册 `Capabilities.ItemHandler.BLOCK`：

- `side=null` → `pot.getItemHandler`；
- 有面 → `SidedInvWrapper(pot, side)`。

这不是“所有厨具都注册了 handler”，也不包含自动把高压锅 BE 类型注册进去。

`AbstractCookingBlockEntity` 的 `WorldlyContainer`：

- 向下主要暴露输出/容器槽；
- 其他面输入；
- Pot 工作时覆写锁定输入/容器，不能提取锁定输入。

先模拟插入、再提交、再读余量。

Forge 厨具源码检索未发现 `getCapability`/`ForgeCapabilities` 对应暴露；不能保证科技管道兼容。  
仍可能因 `implements Container/WorldlyContainer` 支持原版漏斗路径，应按具体类实测。

## 其他库存

- `FridgeBlockEntity`、`RaddlesBlockEntity` `implements Container`；
- 打蛋机仅 `getInventory` 返回 `SimpleContainer`；
- 不能因“有 getInventory”就宣称漏斗能插。

拿到内部库存也不能只 `set` 而不通知/`setChanged`/同步。

## 带状态物品

程序菜、蒸笼打包、筷子夹食、屠宰有额外状态；绕过公开操作方法直接插物可能丢失记账信息。

## 菜单按钮

使用 Minecraft 菜单按钮管线（当前 `containerId` + `buttonId`），不要自建同名 payload。  
正确集成时等待服务端确认；不要在客户端调用 `startProcessing` 然后假装服务器已开工。
