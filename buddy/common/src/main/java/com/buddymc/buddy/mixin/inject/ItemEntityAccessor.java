package com.buddymc.buddy.mixin.inject;

import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read-only access to vanilla's private pickup-delay countdown and its "never" marker. */
@Mixin(ItemEntity.class)
public interface ItemEntityAccessor {

    @Accessor("pickupDelay")
    int buddy$getPickupDelay();

    @Accessor("INFINITE_PICKUP_DELAY")
    static int buddy$infinitePickupDelay() {
        throw new AssertionError();
    }
}
