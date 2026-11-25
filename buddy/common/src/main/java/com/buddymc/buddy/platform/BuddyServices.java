package com.buddymc.buddy.platform;

import com.buddymc.buddy.api.platform.Services;

/** Buddy(内容)问平台要的服务,取法与 Buddy API 的 {@link Services} 相同。 */
public final class BuddyServices {

    public static final IVanillaAccess VANILLA = Services.load(IVanillaAccess.class);

    private BuddyServices() {}
}
