package org.crebs.skpackets.api.entity;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.protocol.player.TextureProperty;
import com.github.retrooper.packetevents.util.MojangAPIUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.crebs.skpackets.api.general.PlayerSkinRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SkinManagerTest {
    @Test
    void missingPlayerOrTexturesReturnNoSkin() {
        try (var bukkit = mockStatic(Bukkit.class); var mojang = mockStatic(MojangAPIUtil.class)) {
            bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
            assertNull(SkinManager.getOfflinePlayer(null));
            assertNull(SkinManager.getOfflinePlayer(" "));
            assertNull(SkinManager.getOfflinePlayer("missingPlayer"));
            mojang.verify(() -> MojangAPIUtil.requestPlayerTextureProperties(null), never());
            UUID id = UUID.randomUUID();
            mojang.when(() -> MojangAPIUtil.requestPlayerUUID("noTextures")).thenReturn(id);
            mojang.when(() -> MojangAPIUtil.requestPlayerTextureProperties(id)).thenReturn(List.of());
            assertNull(SkinManager.getOfflinePlayer("noTextures"));
        }
    }

    @Test
    void onlinePlayerWithoutTexturesAndUncachedOriginalSkinReturnNoSkin() {
        PacketEventsAPI<?> api = mock(PacketEventsAPI.class, RETURNS_DEEP_STUBS);
        Player player = mock(Player.class);
        when(api.getPlayerManager().getUser(player).getProfile().getTextureProperties()).thenReturn(List.of());
        try (var packets = mockStatic(PacketEvents.class)) {
            packets.when(PacketEvents::getAPI).thenReturn(api);
            assertNull(SkinManager.getPlayer(player));
        }
        assertNull(PlayerSkinRegistry.getSkin(UUID.randomUUID()));
    }
    @Test
    void remoteSkinCacheIgnoresPlayerNameCase() {
        String name = "CaseSensitive";
        UUID id = UUID.randomUUID();
        try (var bukkit = mockStatic(Bukkit.class); var mojang = mockStatic(MojangAPIUtil.class)) {
            bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
            mojang.when(() -> MojangAPIUtil.requestPlayerUUID(name)).thenReturn(id);
            mojang.when(() -> MojangAPIUtil.requestPlayerTextureProperties(id)).thenReturn(
                    List.of(new TextureProperty(
                            "textures", "skin", "signature")));

            var first = SkinManager.getOfflinePlayer(name);
            assertNotNull(first);
            assertEquals(first, SkinManager.getOfflinePlayer("casesensitive"));
            mojang.verify(() -> MojangAPIUtil.requestPlayerUUID(anyString()), times(1));
        }
    }

    @Test
    void onlineLookupRunsThroughServerSchedulerBeforeRemoteFetch() {
        PacketEventsAPI<?> api = mock(PacketEventsAPI.class, RETURNS_DEEP_STUBS);
        Player player = mock(Player.class);
        var scheduler = mock(org.bukkit.scheduler.BukkitScheduler.class);
        var plugin = mock(org.crebs.skpackets.SkPackets.class);
        var insideServerTask = new java.util.concurrent.atomic.AtomicBoolean();
        when(scheduler.callSyncMethod(eq(plugin), any())).thenAnswer(call -> {
            insideServerTask.set(true);
            try {
                java.util.concurrent.Callable<?> lookup = call.getArgument(1);
                return java.util.concurrent.CompletableFuture.completedFuture(lookup.call());
            } finally {
                insideServerTask.set(false);
            }
        });
        when(api.getPlayerManager().getUser(player).getProfile().getTextureProperties())
                .thenReturn(List.of(new TextureProperty("textures", "online-skin", "signature")));

        try (var bukkit = mockStatic(Bukkit.class); var packets = mockStatic(PacketEvents.class);
                var instance = mockStatic(org.crebs.skpackets.SkPackets.class);
                var mojang = mockStatic(MojangAPIUtil.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            bukkit.when(() -> Bukkit.getPlayerExact("onlinePlayer")).thenAnswer(call -> {
                assertTrue(insideServerTask.get());
                return player;
            });
            packets.when(PacketEvents::getAPI).thenReturn(api);
            instance.when(org.crebs.skpackets.SkPackets::getInstance).thenReturn(plugin);

            var skin = SkinManager.getOfflinePlayer("onlinePlayer");
            assertNotNull(skin);
            assertEquals("online-skin", skin.properties().getFirst().getValue());
            mojang.verifyNoInteractions();
        }
    }

}
