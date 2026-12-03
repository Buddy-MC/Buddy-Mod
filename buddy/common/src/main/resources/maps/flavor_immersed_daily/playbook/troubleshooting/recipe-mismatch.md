# 排错：提示配方不对

检查：

- `appliance` 是否正确（`pot`/`meatmincer`/`jar`/`wok`…）；
- 运行时 Tag 是否解析出预期物品；
- 原料组数是否够（部分设备一次处理整组）；
- 是否混入了不兼容原料；
- dryer 的 `mode` 是否匹配；
- `need_container` / `container` 是否满足；
- 数据包/KubeJS/第三方模组是否改了配方。

以 `RecipeManager` 和当前菜单的 `matchingRecipes` 为准。  
不要凭中文名猜配方，也不要把相似物品互换。
