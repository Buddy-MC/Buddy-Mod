package com.buddymc.buddy.mixin;

import com.buddymc.buddy.mixin.inject.CraftingMenuAccessor;
import com.buddymc.buddy.mixin.inject.FishingHookAccessor;
import com.buddymc.buddy.mixin.inject.ItemEntityAccessor;
import com.buddymc.buddy.platform.IVanillaAccess;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;

/**
 * {@link IVanillaAccess} 的模组实现,全部经 {@code mixin.inject} 包的 Mixin 访问器。
 * Mixin 配置的包是下一层的 {@code mixin.inject},这里不是 Mixin 声明的包,可以被 ServiceLoader 正常加载。
 */
public final class VanillaAccessImpl implements IVanillaAccess {

    @Override
    public int biteCountdown(FishingHook hook) {
        return ((FishingHookAccessor) (Object) hook).buddy$getNibble();
    }

    @Override
    public int pickupDelay(ItemEntity item) {
        return ((ItemEntityAccessor) item).buddy$getPickupDelay();
    }

    @Override
    public void recomputeCraftingResult(AbstractContainerMenu menu, Level level, Player player,
                                        CraftingContainer grid, ResultContainer result,
                                        RecipeHolder<CraftingRecipe> hint) {
        CraftingMenuAccessor.buddy$recompute(menu, level, player, grid, result, hint);
    }
}
