# 12. 农业与装饰入口

## 成熟作物

`CropHarvestHandler.onRightClickBlock`，主手事件，检查 `FIDCropBlock` 成熟 age。

- 成熟时收获并取消后续物品交互；
- 未成熟交给正常物品逻辑。

不要用破坏代替可重种的右键收获。

## 棍子打果

`FruitHarvestHandler.onRightClickBlock`，持 `minecraft:stick` 右键柱状树干。

- 饱食度 > 0 才参与；
- 连通查找半径 7、最多 512 格；
- 成功增加 6.0 exhaustion 并掉果。

## 骨粉催果

`FruitTreeRipeningHandler`，持 `minecraft:bone_meal` 右键柱状树干。

- 按配置机会催熟连通挂果叶；
- 成功才消耗骨粉；不是每次点击都保证成熟。

## 农业鉴定机

`flavor_immersed_daily:agriculturalappraisalmachine`：

- 持 `Config.getWildDrops` 识别的野生采集物右键，消耗 1 份，随机抽 1..3 次配置掉落；
- 空手或非野生物品右键开 `CropConversionMenu`；
- 随机鉴定不是保证固定产出的配方；
- 作物转换是另一个 GUI，不是凭物品名直接映射。

## 装饰方块

香炉、石狮子是装饰方块；现有修复处理遮挡/形状/朝向，不意味着存在“供奉启动包”。  
灯谜牌、对联、窗花、烟花盒有各自 GUI/实体或网络入口。
