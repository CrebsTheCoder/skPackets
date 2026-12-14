/*
 * MIT License
 *
 * Copyright (c) 2026 3add
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software
 * and associated documentation files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use, copy, modify, merge, publish,
 * distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the
 * Software is furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all copies or
 * substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING
 * BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM,
 * DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */
package org.crebs.skpackets.api.entity;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.player.TextureProperty;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.util.MojangAPIUtil;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.crebs.skpackets.SkPackets;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.UUID;

public class SkinManager {

    private static final Cache<String, Skin> skinCache =
            CacheBuilder.newBuilder().expireAfterAccess(Duration.ofMinutes(5)).build();

    public static @org.jetbrains.annotations.Nullable Skin getPlayer(final Player player) {
        User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
        if (user == null) return null;
        List<TextureProperty> properties = user.getProfile().getTextureProperties();

        return properties.isEmpty() ? null : new Skin(properties);
    }

    public static @org.jetbrains.annotations.Nullable Skin getOfflinePlayer(final String playerName) {

        if (playerName == null || playerName.isBlank()) return null;

        OnlineSkin online;
        if (Bukkit.isPrimaryThread()) {
            online = findOnlineSkin(playerName);
        } else {
            try {
                online = Bukkit.getScheduler().callSyncMethod(SkPackets.getInstance(),
                        () -> findOnlineSkin(playerName)).get();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return null;
            } catch (ExecutionException exception) {
                throw new IllegalStateException("Couldn't read the online player's skin", exception.getCause());
            }
        }
        if (online != null) return online.skin();

        String cacheKey = playerName.toLowerCase(Locale.ROOT);
        Skin skin = skinCache.getIfPresent(cacheKey);
        if (skin != null) {
            return skin;
        }

        UUID uuid = MojangAPIUtil.requestPlayerUUID(playerName);
        if (uuid == null) return null;
        List<TextureProperty> properties = MojangAPIUtil.requestPlayerTextureProperties(uuid);
        if (properties == null || properties.isEmpty()) return null;

        skin = new Skin(properties);
        skinCache.put(cacheKey, skin);

        return skin;
    }
    private static OnlineSkin findOnlineSkin(String name) {
        // match the whole name, but let Bukkit ignore case
        Player player = Bukkit.getPlayerExact(name);
        return player == null ? null : new OnlineSkin(getPlayer(player));
    }

    private record OnlineSkin(@org.jetbrains.annotations.Nullable Skin skin) {}
}
