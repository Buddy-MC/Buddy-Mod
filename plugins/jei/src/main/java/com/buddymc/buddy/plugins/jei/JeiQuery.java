package com.buddymc.buddy.plugins.jei;

import com.buddymc.buddy.api.sdk.Doc;
import net.minecraft.world.item.Item;

/** 查哪一样。 */
public record JeiQuery(@Doc("The item.") Item item) {}
