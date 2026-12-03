# 11. 餐具、筷子、带馅与程序菜

## 餐具部件

`TablewareBlock` 的 `hitPart` 根据命中点局部 X/Z 选择部件；不能只给方块坐标中央点。

- `plate` / `long_plate` 承载食物；
- `small_plate`（SAUCER）承载 `#fid:seasoning`。

手持可食物右键盘子放一份。  
筷子空载右键盘中食物先夹起；不会在夹起当次立刻吃。

## 筷子

- 有夹起份时：右键调味碟可蘸一次；
- 对非调味碟普通右键/对空气 `use` 尝试吃已夹的那份；
- `ChopsticksItem.hasHeldFood/getHeldFood/getHeldBite` 可观察；
- 冷却/正在使用物品/满饱食度会阻止吃。

满饱食度时继续右键可能只被接管，不能由挥手推断吃成功。

## 空手点桌面

优先取食物；空餐具则取餐具并可能移除 `tableware` 方块。

## 物品数据

- `FillingFoodItem`：`filling` 存馅料注册名；缺少 `filling` 不代表不能吃。
- `DishItem` 的 `WokDish` 存 `Items/Hunger/Name/NameColor/Description/Chef/StirCount` 等；`seasoning` 存调味物品 ID。
- `ChopsticksHeld` 存 `Food/Bite/Seasoned`。
- Neo 在 `CUSTOM_DATA`；Forge 在 tag，不能直接复制跨版本序列化字节。

程序菜的食物属性可能按原料/翻炒动态生成，只拿默认注册 `Item` 的 `FoodProperties` 不能覆盖所有堆栈。
