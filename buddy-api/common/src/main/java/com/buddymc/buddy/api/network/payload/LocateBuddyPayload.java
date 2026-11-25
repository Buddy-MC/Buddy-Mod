package com.buddymc.buddy.api.network.payload;

import com.buddymc.buddy.api.Constants;
import com.buddymc.buddy.api.entity.BuddyPlayer;
import com.buddymc.buddy.api.entity.CompanionRegistry;
import com.buddymc.buddy.api.network.BuddyNetwork;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Client → Server: "where are these companions of mine right now?" Sent by the
 * roster panel (and the chat vitals strip) for entities the client can't see —
 * a working companion may be ticking in chunk-ticket-loaded terrain thousands
 * of blocks away, or in another dimension.
 *
 * <p>Answered with one {@link BuddyLocationsPayload} carrying a snapshot per
 * requested UUID. Ownership is enforced per entity: UUIDs that don't resolve
 * to a pet owned by the sender come back {@code found=false} (no oracle for
 * other players' pets).
 */
public record LocateBuddyPayload(List<UUID> entityUuids) implements CustomPacketPayload {

    /** Roster panels are small; cap defends against garbage input. */
    public static final int MAX_UUIDS = 16;

    public static final Type<LocateBuddyPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "locate_buddy"));

    public static final StreamCodec<ByteBuf, LocateBuddyPayload> STREAM_CODEC =
            StreamCodec.composite(
                    UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_UUIDS)),
                    LocateBuddyPayload::entityUuids,
                    LocateBuddyPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Handler invoked on the server main thread. */
    public static void handle(LocateBuddyPayload p, ServerPlayer player) {
        List<BuddyLocationsPayload.Snapshot> out = new ArrayList<>(p.entityUuids().size());
        CompanionRegistry registry = CompanionRegistry.get(player.level().getServer());
        for (UUID uuid : p.entityUuids()) {
            BuddyPlayer buddy = BuddyPlayer.findByUuid(player.level().getServer(), uuid);
            if (buddy != null && buddy.usableBy(player.getUUID())) {
                out.add(BuddyLocationsPayload.Snapshot.live(uuid,
                        buddy.getX(), buddy.getY(), buddy.getZ(),
                        buddy.level().dimension().location().toString(),
                        buddy.getHealth(), buddy.getMaxHealth()));
                continue;
            }
            // Dormant (owner logged out, or not yet respawned this session): fall
            // back to the persistent companion index so the roster can show WHERE
            // it sleeps instead of a useless "offline". Owner-gated — the registry
            // carries ownership and the respawn-hint position.
            CompanionRegistry.Entry entry = registry.find(uuid);
            if (buddy == null && entry != null && entry.usableBy(player.getUUID())) {
                var pos = entry.pos();
                out.add(BuddyLocationsPayload.Snapshot.lastSeen(uuid,
                        pos.getX(), pos.getY(), pos.getZ(),
                        entry.dimension().location().toString()));
                continue;
            }
            out.add(BuddyLocationsPayload.Snapshot.notFound(uuid));
        }
        BuddyNetwork.sendToPlayer(player, new BuddyLocationsPayload(out));
    }
}
