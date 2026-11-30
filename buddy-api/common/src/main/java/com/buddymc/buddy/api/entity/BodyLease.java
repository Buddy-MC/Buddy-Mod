package com.buddymc.buddy.api.entity;

import com.buddymc.buddy.api.platform.ServerLifecycle;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which bodies currently have an external Brain driving them.
 *
 * <p>Under the Agent model the Brain owns the session: a body exists only while
 * a Brain has claimed it. The old owner-presence rule brought every registered
 * companion back as soon as the owner joined, even with no Brain running. That
 * made a world look populated by companions nobody was driving.
 *
 * <p>A claim opens the lease; release, despawn, or a lost Brain connection
 * closes it. {@link Attendance} reads this set, so a normal world join with no
 * Brain leaves every body offline. Summoning still works: the Brain creates the
 * body explicitly and then claims it.
 *
 * <p>Server main thread for writes; reads may come from reconciliation.
 */
public final class BodyLease {

    private static final Set<UUID> LEASED = ConcurrentHashMap.newKeySet();

    static {
        ServerLifecycle.onStopped(BodyLease::clear);
    }

    private BodyLease() {}

    /** An external Brain has claimed this body. */
    public static void lease(UUID companion) {
        if (companion != null) LEASED.add(companion);
    }

    /** The Brain released or lost this body. */
    public static void release(UUID companion) {
        if (companion != null) LEASED.remove(companion);
    }

    public static boolean active(UUID companion) {
        return companion != null && LEASED.contains(companion);
    }

    public static Set<UUID> snapshot() {
        return Set.copyOf(LEASED);
    }

    public static void clear() {
        LEASED.clear();
    }
}
