# 5. 坛子与茶壶

## 坛子 `fidworkblock:jar`

1. 未密封且空闲：持材料逐次右键投料；当前代码不要求滤布。
2. 空手普通右键 `checkRecipe`，匹配才 `seal` 并开始加工。
3. `sealed` 时潜行右键 `unseal`；这不是领取产物，可能中断当前加工。
4. 空闲未密封时潜行空手按 `removeLastInput` 退料。
5. 成品有 `need_container` 时，拿指定容器右键领取；密封着也支持正确容器取成品。

`need_container` 可以是物品 ID 或 `#tag`。未声明时按普通领取分支；不要一概要求玻璃瓶。  
有成品但无所需容器时会提示；拿错物品可能走投料，不要用乱拿物品试探。

## 茶壶 `fidworkblock:teapot`

1. 持材料逐次右键投料；不要求茶壶盖。
2. 空手普通右键，`checkRecipe` 且 `isHeated` 通过后 `seal` 开始冲泡。
3. 密封时潜行开盖；完成后按状态开盖，再空手领取（sealed 分支会拦普通点击）。
4. 空闲未密封潜行空手退最后一份输入。

## 状态

读取 `getInventory / isWorking / hasOutput`。  
物品不够或混料时，重复右键不能解决。
