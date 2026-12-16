package org.crebs.skpackets.support;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.manager.server.ServerManager;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.settings.PacketEventsSettings;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

public final class PacketEventsTestBootstrap {
    private PacketEventsTestBootstrap() {}

    public static synchronized void initialize() {
        if (PacketEvents.getAPI() != null && PacketEvents.getAPI().getSettings() != null) return;
        // PacketEvents builds large registries through this shared API. Keep stubs without retaining every call.
        PacketEventsAPI<?> api = mock(PacketEventsAPI.class, withSettings().stubOnly());
        PacketEventsSettings settings = new PacketEventsSettings();
        ServerManager server = mock(ServerManager.class, withSettings().stubOnly());
        when(api.getSettings()).thenReturn(settings);
        when(api.getLogManager()).thenReturn(mock(com.github.retrooper.packetevents.util.LogManager.class,
                withSettings().stubOnly()));
        when(api.getServerManager()).thenReturn(server);
        when(server.getVersion()).thenReturn(ServerVersion.V_26_3);
        var netty = mock(com.github.retrooper.packetevents.netty.NettyManager.class, withSettings().stubOnly());
        when(api.getNettyManager()).thenReturn(netty);
        when(netty.getByteBufOperator()).thenReturn(new io.github.retrooper.packetevents.impl.netty.buffer.ByteBufOperatorImpl());
        when(netty.getByteBufAllocationOperator()).thenReturn(new io.github.retrooper.packetevents.impl.netty.buffer.ByteBufAllocationOperatorImpl());
        PacketEvents.setAPI(api);
    }
}
