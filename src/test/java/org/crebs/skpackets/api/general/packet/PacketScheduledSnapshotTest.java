package org.crebs.skpackets.api.general.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.EventManager;
import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientKeepAlive;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPluginMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.bukkit.Bukkit;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.crebs.skpackets.SkPackets;
import org.crebs.skpackets.elements.general.event.EvtPacketSendOrReceive.ProcessType;
import org.crebs.skpackets.support.PacketEventsTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PacketScheduledSnapshotTest {
    private static final ServerVersion VERSION = ServerVersion.V_1_21_11;
    private static final PacketListenerPriority PRIORITY = PacketListenerPriority.NORMAL;

    @BeforeAll
    static void initialize() {
        PacketEventsTestBootstrap.initialize();
    }

    @Test
    void snapshotsPreserveNettyEditsAndIsolatePayloadAndEventState() {
        var type = PacketType.Play.Server.PLUGIN_MESSAGE;
        var user = user();
        Object player = new Object();
        try (var fixture = new Dispatch(type, ProcessType.NETTY, ProcessType.SYNC, ProcessType.ASYNC)) {
            ByteBuf wire = Unpooled.buffer();
            var original = new PacketSendEvent(23, type, VERSION, null, user, player, wire) {};
            var sent = new WrapperPlayServerPluginMessage("example:test", new byte[]{1, 2});
            sent.setServerVersion(VERSION);
            sent.setBuffer(wire);
            sent.write();

            fixture.handle = event -> {
                if (event instanceof PacketSendOrReceiveEvent.NettyPacketEvent netty) {
                    assertSame(original, netty.getEvent());
                    message(netty).setChannelName("example:edited");
                    message(netty).getData()[0] = 7;
                    netty.setCancelled(true);
                } else if (event instanceof PacketSendOrReceiveEvent.SyncPacketEvent) {
                    message(event).getData()[0] = 9;
                    ((ByteBuf) event.getEvent().getByteBuf()).setByte(0, 0);
                    event.getEvent().setCancelled(false);
                } else {
                    assertArrayEquals(new byte[]{7, 2}, message(event).getData());
                    assertTrue(event.getEvent().isCancelled());
                }
            };

            try {
                fixture.listener.onPacketSend(original);
                assertTrue(original.isCancelled());
                assertSame(wire, original.getLastUsedWrapper().getBuffer());
                assertEquals("example:edited",
                        ((WrapperPlayServerPluginMessage) original.getLastUsedWrapper()).getChannelName());
                assertEquals(1, fixture.events.size());
            } finally {
                wire.release();
            }

            fixture.sync.getFirst().run();
            fixture.async.getFirst().run();
            var sync = fixture.events.get(1);
            var async = fixture.events.get(2);
            assertNotSame(sync.getEvent(), async.getEvent());
            assertNotSame(sync.getEvent().getByteBuf(), async.getEvent().getByteBuf());
            assertNotSame(sync.getWrapper(), async.getWrapper());
            assertSame(player, async.getEvent().getPlayer());
            assertSame(user, async.getEvent().getUser());
            assertEquals("example:edited", message(async).getChannelName());
            assertArrayEquals(new byte[]{9, 2}, message(sync).getData());
            assertArrayEquals(new byte[]{7, 2},
                    ((WrapperPlayServerPluginMessage) original.getLastUsedWrapper()).getData());
            assertTrue(original.isCancelled());
        }
    }

    @Test
    void scheduledOnlyReceiveReadsThePayloadFromItsOriginalOffset() {
        var type = PacketType.Play.Client.KEEP_ALIVE;
        try (var fixture = new Dispatch(type, ProcessType.SYNC)) {
            ByteBuf wire = Unpooled.buffer().writeByte(42).writeLong(123456);
            wire.readerIndex(1);
            var original = new PacketReceiveEvent(37, type, VERSION, null, user(), null, wire) {};
            try {
                fixture.listener.onPacketReceive(original);
                assertEquals(1, wire.readerIndex());
                assertNull(original.getLastUsedWrapper());
                wire.setLong(1, 1);
            } finally {
                wire.release();
            }
            fixture.sync.getFirst().run();
            var event = fixture.events.getFirst();
            assertInstanceOf(PacketReceiveEvent.class, event.getEvent());
            assertEquals(37, event.getEvent().getPacketId());
            assertEquals(VERSION, event.getEvent().getServerVersion());
            assertEquals(ConnectionState.PLAY, event.getEvent().getConnectionState());
            assertEquals(123456, ((WrapperPlayClientKeepAlive) event.getWrapper()).getId());
        }
    }

    @Test
    void scheduledOnlyListenerSeesEditsFromAnEarlierPacketEventsListener() {
        var type = PacketType.Play.Client.KEEP_ALIVE;
        try (var fixture = new Dispatch(type, ProcessType.ASYNC)) {
            ByteBuf wire = Unpooled.buffer().writeLong(10);
            var original = new PacketReceiveEvent(37, type, VERSION, null, user(), null, wire) {};
            try {
                var earlier = new WrapperPlayClientKeepAlive(original);
                earlier.setId(20);
                original.markForReEncode(true);
                wire.readerIndex(0); // PacketEvents resets this between listeners
                fixture.listener.onPacketReceive(original);
                earlier.setId(30);
            } finally {
                wire.release();
            }
            fixture.async.getFirst().run();
            var event = fixture.events.getFirst();
            assertEquals(20, ((WrapperPlayClientKeepAlive) event.getWrapper()).getId());
        }
    }

    private static WrapperPlayServerPluginMessage message(PacketSendOrReceiveEvent event) {
        return (WrapperPlayServerPluginMessage) event.getWrapper();
    }

    private static User user() {
        return new User(null, ConnectionState.PLAY, VERSION.toClientVersion(), null);
    }

    private static final class Dispatch implements AutoCloseable {
        final List<PacketSendOrReceiveEvent> events = new ArrayList<>();
        final List<Runnable> sync = new ArrayList<>();
        final List<Runnable> async = new ArrayList<>();
        Consumer<PacketSendOrReceiveEvent> handle = event -> {};
        final PacketListener listener;

        private final org.mockito.MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
        private final org.mockito.MockedStatic<SkPackets> pluginInstance = mockStatic(SkPackets.class);
        private final EventManager previousManager;

        Dispatch(PacketTypeCommon type, ProcessType... processes) {
            var api = PacketEvents.getAPI();
            previousManager = api.getEventManager();
            var manager = mock(EventManager.class);
            when(api.getEventManager()).thenReturn(manager);
            var registration = mock(com.github.retrooper.packetevents.event.PacketListenerCommon.class);
            when(manager.registerListener(any(PacketListener.class), eq(PRIORITY))).thenReturn(registration);

            var server = mock(PluginManager.class);
            var scheduler = mock(BukkitScheduler.class);
            var plugin = mock(SkPackets.class);
            bukkit.when(Bukkit::getPluginManager).thenReturn(server);
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            pluginInstance.when(SkPackets::getInstance).thenReturn(plugin);
            doAnswer(call -> {
                PacketSendOrReceiveEvent event = call.getArgument(0);
                events.add(event);
                handle.accept(event);
                return null;
            }).when(server).callEvent(any(PacketSendOrReceiveEvent.class));
            when(scheduler.runTask(eq(plugin), any(Runnable.class))).thenAnswer(call -> {
                sync.add(call.getArgument(1));
                return null;
            });
            when(scheduler.runTaskAsynchronously(eq(plugin), any(Runnable.class))).thenAnswer(call -> {
                async.add(call.getArgument(1));
                return null;
            });

            for (ProcessType process : processes) {
                PacketSendOrReceiveListener.registerListener(type, process, PRIORITY);
            }
            var captor = ArgumentCaptor.forClass(PacketListener.class);
            verify(manager).registerListener(captor.capture(), eq(PRIORITY));
            listener = captor.getValue();
        }

        @Override
        public void close() {
            PacketSendOrReceiveListener.close();
            when(PacketEvents.getAPI().getEventManager()).thenReturn(previousManager);
            pluginInstance.close();
            bukkit.close();
        }
    }
}
