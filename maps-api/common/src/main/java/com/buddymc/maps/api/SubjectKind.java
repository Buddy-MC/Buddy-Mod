package com.buddymc.maps.api;

/**
 * MAPS 的 Subject 种类。
 *
 * <p>这不是 Minecraft 的类层次：方块、实体、物品、菜单在 MC 里没有共同父类。
 * 这里只给 Consumer 一个稳定的分类，用它决定去哪个 Provider 查状态。
 */
public enum SubjectKind {
    /** 世界里的一个方块，通常带 dimension + x/y/z。 */
    BLOCK,
    /** 世界里的一个实体，通常带 dimension + uuid。 */
    ENTITY,
    /** 一个 ItemStack / 物品栏槽位，通常带 owner + slot 或物品 uuid。 */
    ITEM,
    /** 一个打开中的 AbstractContainerMenu，通常带 session + containerId。 */
    MENU,
    /** 一组由模组自己定义的网络 / 多方块 / 结构，通常带 network id 或锚点。 */
    NETWORK
}
