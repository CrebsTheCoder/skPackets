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
package org.crebs.skpackets.api.simple;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;

import io.github.retrooper.packetevents.util.SpigotConversionUtil;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.crebs.skpackets.api.entity.metadata.EntityMeta;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class GlowingEntityManager {

    private static final Map<Integer, Set<UUID>> glowingMap = new ConcurrentHashMap<>();

    public static boolean hasGlowingEntities() {
        return !glowingMap.isEmpty();
    }

    public static void clear() {
        glowingMap.clear();
    }

    public static void setGlowingReceivers(int glowingEntityId, List<UUID> glowingReceivers) {
        setGlowingReceivers(glowingEntityId, SpigotConversionUtil.getEntityById(null, glowingEntityId), glowingReceivers);
    }

    public static void setGlowingReceivers(Entity entity, List<UUID> glowingReceivers) {
        setGlowingReceivers(entity.getEntityId(), entity, glowingReceivers);
    }

    private static void setGlowingReceivers(int glowingEntityId, Entity glowingEntity, List<UUID> glowingReceivers) {
        if (glowingReceivers == null) {
            return;
        }
        if (glowingEntity == null) {
            glowingMap.remove(glowingEntityId);
            return;
        }

        if (glowingReceivers.isEmpty()) {
            clearGlowingReceivers(glowingEntityId, glowingEntity);
            return;
        }

        Set<UUID> receivers = ConcurrentHashMap.newKeySet(glowingReceivers.size());
        receivers.addAll(glowingReceivers);
        Set<UUID> old = glowingMap.put(glowingEntityId, receivers);
        if (old == null) {
            sendGlowPacket(glowingEntity, receivers, true);
            return;
        }

        Set<UUID> removed = new HashSet<>(old);
        removed.removeAll(receivers);
        Set<UUID> added = new HashSet<>(receivers);
        added.removeAll(old);
        sendGlowPacket(glowingEntity, removed, false);
        sendGlowPacket(glowingEntity, added, true);
    }

    public static void setGlowingReceivers(int glowingEntity, UUID glowingReceiver) {
        setGlowingReceivers(glowingEntity, Collections.singletonList(glowingReceiver));
    }

    public static void addGlowingReceivers(int glowingEntityId, Collection<UUID> playersToAdd) {
        addGlowingReceivers(glowingEntityId, SpigotConversionUtil.getEntityById(null, glowingEntityId), playersToAdd);
    }

    public static void addGlowingReceivers(Entity entity, Collection<UUID> playersToAdd) {
        addGlowingReceivers(entity.getEntityId(), entity, playersToAdd);
    }

    private static void addGlowingReceivers(int glowingEntityId, Entity glowingEntity, Collection<UUID> playersToAdd) {
        if (glowingEntity == null || playersToAdd == null || playersToAdd.isEmpty()) {
            return;
        }

        Set<UUID> newlyAddedReceivers = new HashSet<>();

        Set<UUID> receiversList =
                glowingMap.computeIfAbsent(glowingEntityId, k -> ConcurrentHashMap.newKeySet());

        for (UUID playerToAdd : playersToAdd) {
            if (receiversList.add(playerToAdd)) {
                newlyAddedReceivers.add(playerToAdd);
            }
        }

        sendGlowPacket(glowingEntity, newlyAddedReceivers, true);
    }

    public static void addGlowingReceiver(int glowingEntity, UUID playerToAdd) {
        addGlowingReceivers(glowingEntity, Collections.singletonList(playerToAdd));
    }

    public static void removeGlowingReceivers(int glowingEntityId, Collection<UUID> playersToRemove) {
        removeGlowingReceivers(glowingEntityId, SpigotConversionUtil.getEntityById(null, glowingEntityId), playersToRemove);
    }

    public static void removeGlowingReceivers(Entity entity, Collection<UUID> playersToRemove) {
        removeGlowingReceivers(entity.getEntityId(), entity, playersToRemove);
    }

    private static void removeGlowingReceivers(int glowingEntityId, Entity glowingEntity, Collection<UUID> playersToRemove) {
        if (playersToRemove == null || playersToRemove.isEmpty()) {
            return;
        }

        Set<UUID> receivers = glowingMap.get(glowingEntityId);

        if (receivers != null) {
            Set<UUID> removedReceivers = new HashSet<>();

            for (UUID playerToRemove : playersToRemove) {
                if (receivers.remove(playerToRemove)) {
                    removedReceivers.add(playerToRemove);
                }
            }

            sendGlowPacket(glowingEntity, removedReceivers, false);

            if (receivers.isEmpty()) {
                glowingMap.remove(glowingEntityId);
            }
        }
    }

    public static void removeGlowingReceiver(int glowingEntity, UUID playerToRemove) {
        removeGlowingReceivers(glowingEntity, Collections.singletonList(playerToRemove));
    }

    public static void clearGlowingReceivers(int glowingEntityId) {
        clearGlowingReceivers(glowingEntityId, SpigotConversionUtil.getEntityById(null, glowingEntityId));
    }

    public static void clearGlowingReceivers(Entity entity) {
        clearGlowingReceivers(entity.getEntityId(), entity);
    }

    private static void clearGlowingReceivers(int glowingEntityId, Entity glowingEntity) {
        Set<UUID> oldReceivers = glowingMap.remove(glowingEntityId);

        if (glowingEntity != null && oldReceivers != null) {
            sendGlowPacket(glowingEntity, oldReceivers, false);
        }
    }

    public static void forgetEntity(int entityId) {
        glowingMap.remove(entityId);
    }

    public static void forgetViewer(UUID viewerId) {
        if (viewerId == null) {
            return;
        }
        glowingMap.forEach((entityId, receivers) -> glowingMap.computeIfPresent(entityId, (id, current) -> {
            current.remove(viewerId);
            return current.isEmpty() ? null : current;
        }));
    }

    public static boolean isGlowingFor(int entityId, UUID receiverId) {
        if (receiverId == null) {
            return false;
        }
        Set<UUID> receiverIds = glowingMap.get(entityId);
        if (receiverIds == null) {
            return false;
        }

        return receiverIds.contains(receiverId);
    }

    public static List<UUID> getGlowingReceivers(int glowingEntity) {
        Set<UUID> receivers = glowingMap.get(glowingEntity);
        return receivers == null ? List.of() : List.copyOf(receivers);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void sendGlowPacket(
            Entity glowingEntity, Collection<UUID> receivers, boolean shouldGlow) {
        if (glowingEntity == null || receivers.isEmpty()) {
            return;
        }

        EntityMeta meta =
                EntityMeta.createMeta(
                        glowingEntity.getEntityId(),
                        SpigotConversionUtil.fromBukkitEntityType(glowingEntity.getType()));
        meta.readPacket(
                new WrapperPlayServerEntityMetadata(
                        glowingEntity.getEntityId(),
                        SpigotConversionUtil.getEntityMetadata(glowingEntity)));
        meta.entity()
                .setFlag(
                        me.tofaa.entitylib.meta.MetaFields.Entity.GLOWING,
                        shouldGlow || glowingEntity.isGlowing());
        WrapperPlayServerEntityMetadata packet = meta.createPacket();

        for (UUID receiverUUID : receivers) {
            Player receiver = Bukkit.getPlayer(receiverUUID);
            if (receiver != null && receiver.isOnline()) {
                PacketEvents.getAPI().getPlayerManager().sendPacket(receiver, packet);
            }
        }
    }
}
