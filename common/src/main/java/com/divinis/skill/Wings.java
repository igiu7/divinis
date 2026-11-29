package com.divinis.skill;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.divinis.Divinis;
import com.divinis.mixin.ServerGamePacketListenerAccessor;
import com.divinis.net.WingsPayloads;

import net.minecraft.server.level.ServerPlayer;
import com.divinis.platform.bus.SubscribeEvent;
import com.divinis.platform.bus.EventBusSubscriber;
import com.divinis.platform.event.PlayerEvent;
import com.divinis.platform.event.PlayerTickEvent;
import com.divinis.platform.net.PacketDistributor;

/**
 * The flame wings: a key (client.WingsClient) puts them out or away. The server keeps whose are out and tells everyone
 * who sees the player; the client flies them (client.WingsClient) and plays them (client.WingAnim, client.WingsLayer).
 * While they are out the player does not take fall damage (unless diving: sneaking in the air) and is not kicked for
 * flying. Not kept over a relog or death: the wings start put away.
 */
@EventBusSubscriber(modid = Divinis.MODID)
public final class Wings {
    private static final int DEBOUNCE = 4; // ticks between two presses

    /** player -> the game time they last pressed the key; present = the wings are out */
    private static final Map<UUID, Long> OUT = new HashMap<>();
    private static final Map<UUID, Long> LAST = new HashMap<>();

    private Wings() {}

    /** Who may put the wings out: everyone, for now. */
    public static boolean allowed(ServerPlayer player) {
        return true;
    }

    public static boolean out(ServerPlayer player) {
        return OUT.containsKey(player.getUUID());
    }

    public static void toggle(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isSleeping()) return;
        long now = player.level().getGameTime();
        Long last = LAST.get(player.getUUID());
        if (last != null && now - last < DEBOUNCE) return;
        LAST.put(player.getUUID(), now);
        if (out(player)) {
            OUT.remove(player.getUUID());
        } else {
            if (!allowed(player)) return;
            OUT.put(player.getUUID(), now);
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new WingsPayloads.State(player.getId(), out(player), false));
    }

    private static void putAway(ServerPlayer player) {
        if (OUT.remove(player.getUUID()) != null) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new WingsPayloads.State(player.getId(), false, false));
        }
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || OUT.isEmpty() || !out(player)) return;
        if (player.isSpectator()) {
            putAway(player);
            return;
        }
        if (!player.isShiftKeyDown()) player.fallDistance = 0;
        ((ServerGamePacketListenerAccessor) player.connection).divinis$setAboveGroundTickCount(0);
    }

    /** Someone comes into view: their wings, if out. */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer target && out(target)) {
            PacketDistributor.sendToPlayer(viewer, new WingsPayloads.State(target.getId(), true, true));
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.isEndConquered()) putAway(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        OUT.remove(event.getEntity().getUUID());
        LAST.remove(event.getEntity().getUUID());
    }
}
