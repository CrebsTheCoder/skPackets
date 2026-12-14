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
package org.crebs.skpackets.api.general.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.*;
import com.github.retrooper.packetevents.netty.buffer.ByteBufHelper;
import com.github.retrooper.packetevents.netty.buffer.UnpooledByteBufAllocationHelper;
import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;

import org.bukkit.Bukkit;
import org.crebs.skpackets.SkPackets;
import org.crebs.skpackets.elements.general.event.EvtPacketSendOrReceive.ProcessType;
import org.jspecify.annotations.NonNull;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class PacketSendOrReceiveListener implements PacketListener {

    private static final Map<
                    PacketListenerPriority, Map<PacketTypeCommon, Map<ProcessType, Integer>>>
            ACTIVE_LISTENERS = new ConcurrentHashMap<>();

    private static final Map<PacketListenerPriority, Map<ProcessType, Integer>> GLOBAL_LISTENERS =
            new ConcurrentHashMap<>();

    private final PacketListenerPriority priority;
    private static final Map<PacketListenerPriority, PacketListenerCommon> REGISTERED =
            new EnumMap<>(PacketListenerPriority.class);

    public static synchronized void close() {
        REGISTERED.values().forEach(PacketEvents.getAPI().getEventManager()::unregisterListener);
        REGISTERED.clear();
        ACTIVE_LISTENERS.clear();
        GLOBAL_LISTENERS.clear();
        PacketAccessManager.clearEventFactories();
    }

    private PacketSendOrReceiveListener(PacketListenerPriority priority) {
        this.priority = priority;
    }

    public static synchronized void registerListener(
            PacketTypeCommon type, ProcessType way, PacketListenerPriority priority) {
        if (type == null) {
            GLOBAL_LISTENERS
                    .computeIfAbsent(priority, k -> new ConcurrentHashMap<>())
                    .merge(way, 1, Integer::sum);
        } else {
            ACTIVE_LISTENERS
                    .computeIfAbsent(priority, k -> new ConcurrentHashMap<>())
                    .computeIfAbsent(type, k -> new ConcurrentHashMap<>())
                    .merge(way, 1, Integer::sum);
        }

        REGISTERED.computeIfAbsent(
                priority,
                p ->
                        PacketEvents.getAPI()
                                .getEventManager()
                                .registerListener(new PacketSendOrReceiveListener(p), p));
    }

    public static synchronized void unregisterListener(
            PacketTypeCommon type, ProcessType way, PacketListenerPriority priority) {
        Map<PacketTypeCommon, Map<ProcessType, Integer>> specific = ACTIVE_LISTENERS.get(priority);
        Map<ProcessType, Integer> counts =
                type == null
                        ? GLOBAL_LISTENERS.get(priority)
                        : specific == null ? null : specific.get(type);
        if (counts == null) {
            return;
        }
        counts.computeIfPresent(way, (key, count) -> count == 1 ? null : count - 1);
        if (counts.isEmpty()) {
            if (type == null) {
                GLOBAL_LISTENERS.remove(priority);
            } else {
                specific.remove(type);
                if (specific.isEmpty()) {
                    ACTIVE_LISTENERS.remove(priority);
                }
            }
        }
        if (!GLOBAL_LISTENERS.containsKey(priority) && !ACTIVE_LISTENERS.containsKey(priority)) {
            PacketListenerCommon listener = REGISTERED.remove(priority);
            if (listener != null) {
                PacketEvents.getAPI().getEventManager().unregisterListener(listener);
            }
        }
    }

    @Override
    public void onPacketReceive(@NonNull PacketReceiveEvent event) {
        trigger(event, priority);
    }

    @Override
    public void onPacketSend(@NonNull PacketSendEvent event) {
        trigger(event, priority);
    }

    private static void trigger(ProtocolPacketEvent event, PacketListenerPriority priority) {
        PacketTypeCommon type = event.getPacketType();

        Map<PacketTypeCommon, Map<ProcessType, Integer>> specificListeners =
                ACTIVE_LISTENERS.get(priority);
        Map<ProcessType, Integer> specificWays =
                specificListeners == null ? null : specificListeners.get(type);
        Map<ProcessType, Integer> globalWays = GLOBAL_LISTENERS.get(priority);
        boolean netty = listens(specificWays, globalWays, ProcessType.NETTY);
        boolean sync = listens(specificWays, globalWays, ProcessType.SYNC);
        boolean async = listens(specificWays, globalWays, ProcessType.ASYNC);
        if (!netty && !sync && !async) {
            return;
        }

        PacketWrapper<?> nettyWrapper = null;
        boolean scheduled = sync || async;
        Object originalBuffer = scheduled ? event.getByteBuf() : null;
        int payloadStart = scheduled ? ByteBufHelper.readerIndex(originalBuffer) : 0;
        if (netty) {
            nettyWrapper = getWrapper(type, event);
            if (nettyWrapper == null) return;
            if (priority != PacketListenerPriority.MONITOR) {
                event.markForReEncode(true);
            }
            Bukkit.getPluginManager().callEvent(
                    new PacketSendOrReceiveEvent.NettyPacketEvent(event, nettyWrapper, priority));
        }

        if (!scheduled) return;

        PacketWrapper<?> edited = event.getLastUsedWrapper();
        if (edited == null) edited = nettyWrapper;
        byte[] payload = edited == null
                ? copyPayload(originalBuffer, payloadStart) : encodePayload(edited);

        // decode here while the connection's registries still match
        // scripts can keep the packet after the event, so each gets its own heap buffer
        var syncEvent = sync ? scheduledEvent(event, priority, async ? payload.clone() : payload, false) : null;
        var asyncEvent = async ? scheduledEvent(event, priority, payload, true) : null;
        if (syncEvent == null && asyncEvent == null) return;

        var scheduler = Bukkit.getScheduler();
        var plugin = SkPackets.getInstance();
        if (syncEvent != null) {
            scheduler.runTask(plugin, () -> Bukkit.getPluginManager().callEvent(syncEvent));
        }
        if (asyncEvent != null) {
            scheduler.runTaskAsynchronously(plugin, () -> Bukkit.getPluginManager().callEvent(asyncEvent));
        }
    }

    private static byte[] encodePayload(PacketWrapper<?> wrapper) {
        Object buffer = UnpooledByteBufAllocationHelper.buffer();
        Object original = wrapper.getBuffer();
        try {
            // the original bytes don't include Netty edits yet
            wrapper.setBuffer(buffer);
            wrapper.write();
            return ByteBufHelper.copyBytes(buffer);
        } finally {
            wrapper.setBuffer(original);
            ByteBufHelper.release(buffer);
        }
    }

    private static byte[] copyPayload(Object buffer, int start) {
        byte[] payload = new byte[ByteBufHelper.writerIndex(buffer) - start];
        ByteBufHelper.getBytes(buffer, start, payload);
        return payload;
    }

    private static PacketSendOrReceiveEvent scheduledEvent(ProtocolPacketEvent original,
            PacketListenerPriority priority, byte[] payload, boolean async) {
        Object buffer = UnpooledByteBufAllocationHelper.wrappedBuffer(payload);
        boolean delivered = false;
        try {
            ProtocolPacketEvent snapshot = snapshotEvent(original, buffer);
            snapshot.setCancelled(original.isCancelled());
            snapshot.markForReEncode(original.needsReEncode());
            PacketWrapper<?> wrapper = getWrapper(original.getPacketType(), snapshot);
            if (wrapper == null) return null;
            if (wrapper.getBuffer() != buffer) {
                throw new IllegalStateException("Packet factory didn't decode the snapshot for "
                        + original.getPacketType());
            }
            ByteBufHelper.readerIndex(buffer, 0);
            delivered = true;
            return async
                    ? new PacketSendOrReceiveEvent.AsyncPacketEvent(snapshot, wrapper, priority)
                    : new PacketSendOrReceiveEvent.SyncPacketEvent(snapshot, wrapper, priority);
        } finally {
            if (!delivered) ByteBufHelper.release(buffer);
        }
    }

    private static ProtocolPacketEvent snapshotEvent(ProtocolPacketEvent event, Object buffer) {
        var state = event.getConnectionState();
        boolean translation = event.isAutoProtocolTranslation();
        // these constructors keep the original packet ID without looking it up again
        if (event instanceof PacketSendEvent) {
            return new PacketSendEvent(event.getPacketId(), event.getPacketType(), event.getServerVersion(),
                    event.getChannel(), event.getUser(), event.getPlayer(), buffer) {
                @Override public ConnectionState getConnectionState() {
                    return state;
                }

                @Override public boolean isAutoProtocolTranslation() {
                    return translation;
                }
            };
        }
        return new PacketReceiveEvent(event.getPacketId(), event.getPacketType(), event.getServerVersion(),
                event.getChannel(), event.getUser(), event.getPlayer(), buffer) {
            @Override public ConnectionState getConnectionState() {
                return state;
            }

            @Override public boolean isAutoProtocolTranslation() {
                return translation;
            }
        };
    }

    private static PacketWrapper<?> getWrapper(PacketTypeCommon type, ProtocolPacketEvent event) {
        try {
            return PacketAccessManager.wrap(type, event);
        } catch (RuntimeException exception) {
            throw new IllegalStateException("Couldn't read packet: " + type, exception);
        }
    }

    private static boolean listens(
            Map<ProcessType, Integer> specific,
            Map<ProcessType, Integer> global,
            ProcessType type) {
        return (specific != null && specific.containsKey(type))
                || (global != null && global.containsKey(type));
    }
}
