package org.crebs.skpackets.api.simple;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.crebs.skpackets.support.PacketEventsTestBootstrap;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;

class FakeEquipmentManagerTest {
    @Test
    void resetAndDespawn() {
        PacketEventsTestBootstrap.initialize();
        World world = mock(World.class);
        Player first = viewer(world);
        Player second = viewer(world);
        LivingEntity target = mock(LivingEntity.class);
        when(target.getWorld()).thenReturn(world);
        when(target.isValid()).thenReturn(true);
        when(target.getEntityId()).thenReturn(42);
        when(target.getUniqueId()).thenReturn(UUID.randomUUID());

        ItemStack item = mock(ItemStack.class);
        when(item.clone()).thenReturn(item);
        var encoded = mock(com.github.retrooper.packetevents.protocol.item.ItemStack.class);
        when(encoded.copy()).thenReturn(encoded);
        var version = PacketEvents.getAPI().getServerManager().getVersion();
        var api = mock(PacketEventsAPI.class, RETURNS_DEEP_STUBS);
        when(api.getServerManager().getVersion()).thenReturn(version);
        PluginManager plugins = mock(PluginManager.class);

        try (var bukkit = mockStatic(Bukkit.class); var packets = mockStatic(PacketEvents.class);
                var conversion = mockStatic(SpigotConversionUtil.class)) {
            bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
            bukkit.when(Bukkit::getPluginManager).thenReturn(plugins);
            packets.when(PacketEvents::getAPI).thenReturn(api);
            conversion.when(() -> SpigotConversionUtil.fromBukkitItemStack(item)).thenReturn(encoded);

            var manager = new FakeEquipmentManager(mock(JavaPlugin.class));
            manager.show(first, target, EquipmentSlot.HEAD, item, true);
            manager.show(second, target, EquipmentSlot.HEAD, item, true);
            manager.reset(first, target);

            PacketSendEvent forFirst = equipmentEvent(first);
            PacketSendEvent forSecond = equipmentEvent(second);
            try (var wrappers = mockConstruction(WrapperPlayServerEntityEquipment.class, (wrapper, context) -> {
                when(wrapper.getEntityId()).thenReturn(42);
                when(wrapper.getEquipment()).thenReturn(List.of());
            })) {
                manager.onPacketSend(forFirst);
                manager.onPacketSend(forSecond);
                verify(forFirst, never()).markForReEncode(true);
                verify(forSecond).markForReEncode(true);
                verify(wrappers.constructed().getLast()).setEquipment(argThat(entries ->
                        entries.size() == 1 && entries.getFirst().getItem() == encoded));

                manager.onRemove(new EntityRemoveEvent(target, EntityRemoveEvent.Cause.DESPAWN));
                PacketSendEvent afterRemoval = equipmentEvent(second);
                manager.onPacketSend(afterRemoval);
                verify(afterRemoval, never()).markForReEncode(true);
            }
        }
    }

    private static Player viewer(World world) {
        Player player = mock(Player.class);
        when(player.isOnline()).thenReturn(true);
        when(player.getWorld()).thenReturn(world);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        return player;
    }

    private static PacketSendEvent equipmentEvent(Player viewer) {
        PacketSendEvent event = mock(PacketSendEvent.class, RETURNS_DEEP_STUBS);
        when(event.getPacketType()).thenReturn(PacketType.Play.Server.ENTITY_EQUIPMENT);
        UUID viewerId = viewer.getUniqueId();
        when(event.getUser().getUUID()).thenReturn(viewerId);
        return event;
    }
}
