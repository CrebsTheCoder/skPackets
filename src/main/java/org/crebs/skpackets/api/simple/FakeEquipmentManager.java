package org.crebs.skpackets.api.simple;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class FakeEquipmentManager extends PacketListenerAbstract
        implements Listener, AutoCloseable {
    private record Key(UUID viewer, UUID target) {}

    private final Map<Key, Map<EquipmentSlot, ItemStack>> overrides = new ConcurrentHashMap<>();
    private final Map<Integer, UUID> entityIds = new ConcurrentHashMap<>();
    private final JavaPlugin plugin;
    private volatile boolean closed;

    public FakeEquipmentManager(JavaPlugin plugin) {
        super(PacketListenerPriority.HIGHEST);
        this.plugin = plugin;
        PacketEvents.getAPI().getEventManager().registerListener(this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void show(
            Player viewer,
            LivingEntity target,
            org.bukkit.inventory.EquipmentSlot slot,
            org.bukkit.inventory.ItemStack item,
            boolean persistent) {
        if (!Bukkit.isPrimaryThread())
            throw new IllegalStateException("Change fake equipment on the server thread");
        if (!viewer.isOnline() || !target.isValid() || !viewer.getWorld().equals(target.getWorld()))
            return;
        EquipmentSlot packetSlot = packetSlot(slot);
        ItemStack encoded = SpigotConversionUtil.fromBukkitItemStack(item.clone());
        Key key = new Key(viewer.getUniqueId(), target.getUniqueId());
        if (persistent) {
            entityIds.put(target.getEntityId(), key.target());
            overrides.compute(key, (ignored, slots) -> withSlot(slots, packetSlot, encoded.copy()));
        } else {
            removeSlot(key, target.getEntityId(), packetSlot);
        }
        send(viewer, target.getEntityId(), Map.of(packetSlot, encoded));
    }

    public void reset(Player viewer, LivingEntity target, org.bukkit.inventory.EquipmentSlot slot) {
        if (!Bukkit.isPrimaryThread())
            throw new IllegalStateException("Change fake equipment on the server thread");
        EquipmentSlot packetSlot = packetSlot(slot);
        removeSlot(new Key(viewer.getUniqueId(), target.getUniqueId()), target.getEntityId(), packetSlot);
        if (viewer.isOnline() && target.isValid() && viewer.getWorld().equals(target.getWorld())
                && target.getEquipment() != null) {
            send(viewer, target.getEntityId(), Map.of(packetSlot,
                    SpigotConversionUtil.fromBukkitItemStack(target.getEquipment().getItem(slot))));
        }
    }

    public void reset(Player viewer, LivingEntity target) {
        if (!Bukkit.isPrimaryThread())
            throw new IllegalStateException("Change fake equipment on the server thread");
        Key key = new Key(viewer.getUniqueId(), target.getUniqueId());
        if (overrides.remove(key) != null) forgetUnusedId(target.getEntityId(), key.target());
        if (!viewer.isOnline() || !target.isValid() || !viewer.getWorld().equals(target.getWorld())
                || target.getEquipment() == null) return;
        var slots = new EnumMap<EquipmentSlot, ItemStack>(EquipmentSlot.class);
        for (org.bukkit.inventory.EquipmentSlot slot : org.bukkit.inventory.EquipmentSlot.values()) {
            if ((slot == org.bukkit.inventory.EquipmentSlot.BODY
                    || slot == org.bukkit.inventory.EquipmentSlot.SADDLE)
                    && !target.canUseEquipmentSlot(slot)) continue;
            slots.put(packetSlot(slot),
                    SpigotConversionUtil.fromBukkitItemStack(target.getEquipment().getItem(slot)));
        }
        send(viewer, target.getEntityId(), slots);
    }

    public static EquipmentSlot packetSlot(org.bukkit.inventory.EquipmentSlot slot) {
        return switch (slot) {
            case HAND -> EquipmentSlot.MAIN_HAND;
            case OFF_HAND -> EquipmentSlot.OFF_HAND;
            case HEAD -> EquipmentSlot.HELMET;
            case CHEST -> EquipmentSlot.CHEST_PLATE;
            case LEGS -> EquipmentSlot.LEGGINGS;
            case FEET -> EquipmentSlot.BOOTS;
            case BODY -> EquipmentSlot.BODY;
            case SADDLE -> EquipmentSlot.SADDLE;
        };
    }

    @Override
    public void onPacketSend(@org.jetbrains.annotations.NotNull PacketSendEvent event) {
        if (closed || overrides.isEmpty() || event.isCancelled()) return;
        var type = event.getPacketType();
        if (type != PacketType.Play.Server.ENTITY_EQUIPMENT && type != PacketType.Play.Server.SPAWN_ENTITY) return;
        UUID viewer = event.getUser().getUUID();
        if (viewer == null) return;
        if (type == PacketType.Play.Server.ENTITY_EQUIPMENT) {
            var packet = new WrapperPlayServerEntityEquipment(event);
            UUID target = entityIds.get(packet.getEntityId());
            if (target == null) return;
            var appearance = overrides.get(new Key(viewer, target));
            if (appearance == null) return;
            var slots = new EnumMap<EquipmentSlot, ItemStack>(EquipmentSlot.class);
            packet.getEquipment().forEach(entry -> slots.put(entry.getSlot(), entry.getItem()));
            appearance.forEach((slot, item) -> slots.put(slot, item.copy()));
            packet.setEquipment(
                    slots.entrySet().stream()
                            .map(entry -> new Equipment(entry.getKey(), entry.getValue()))
                            .toList());
            event.markForReEncode(true);
        } else if (type == PacketType.Play.Server.SPAWN_ENTITY) {
            var packet = new WrapperPlayServerSpawnEntity(event);
            UUID target = packet.getUUID().orElse(null);
            if (target == null) return;
            Key key = new Key(viewer, target);
            if (!overrides.containsKey(key)) return;
            entityIds.put(packet.getEntityId(), target);
            event.getTasksAfterSend()
                    .add(
                            () -> {
                                if (!closed)
                                    Bukkit.getScheduler().runTask(plugin, () -> reapply(key));
                            });
        }
    }

    private void reapply(Key key) {
        if (closed) return;
        var appearance = overrides.get(key);
        Player viewer = Bukkit.getPlayer(key.viewer());
        if (appearance == null || viewer == null) return;
        var target = Bukkit.getEntity(key.target());
        if (target == null || !target.isValid()) return;
        entityIds.put(target.getEntityId(), target.getUniqueId());
        if (viewer.getWorld().equals(target.getWorld()))
            send(viewer, target.getEntityId(), appearance);
    }

    private void send(Player viewer, int entity, Map<EquipmentSlot, ItemStack> slots) {
        var entries =
                slots.entrySet().stream()
                        .map(entry -> new Equipment(entry.getKey(), entry.getValue().copy()))
                        .toList();
        PacketEvents.getAPI()
                .getPlayerManager()
                .sendPacketSilently(viewer, new WrapperPlayServerEntityEquipment(entity, entries));
    }

    private static Map<EquipmentSlot, ItemStack> withSlot(
            Map<EquipmentSlot, ItemStack> previous, EquipmentSlot slot, ItemStack item) {
        var slots = new EnumMap<EquipmentSlot, ItemStack>(EquipmentSlot.class);
        if (previous != null) slots.putAll(previous);
        if (item == null) slots.remove(slot);
        else slots.put(slot, item);
        return slots.isEmpty() ? null : Map.copyOf(slots);
    }

    private void removeSlot(Key key, int entityId, EquipmentSlot slot) {
        var previous = overrides.get(key);
        if (previous == null || !previous.containsKey(slot)) return;
        if (overrides.computeIfPresent(key, (ignored, slots) -> withSlot(slots, slot, null)) == null) {
            forgetUnusedId(entityId, key.target());
        }
    }

    private void forgetUnusedId(int entityId, UUID target) {
        for (Key key : overrides.keySet()) {
            if (key.target().equals(target)) return;
        }
        entityIds.remove(entityId, target);
    }

    private void forgetTargets(Set<UUID> targets) {
        overrides.keySet().removeIf(key -> targets.contains(key.target()));
        entityIds.values().removeIf(targets::contains);
    }

    private void refresh(Player player) {
        UUID id = player.getUniqueId();
        entityIds.entrySet().removeIf(entry -> entry.getValue().equals(id)
                && entry.getKey() != player.getEntityId());
        if (overrides.keySet().stream().noneMatch(key -> key.viewer().equals(id) || key.target().equals(id))) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (closed) return;
            overrides.keySet().stream()
                    .filter(key -> key.viewer().equals(id) || key.target().equals(id))
                    .forEach(this::reapply);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        entityIds.values().removeIf(id -> id.equals(event.getPlayer().getUniqueId()));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) { refresh(event.getPlayer()); }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) { refresh(event.getPlayer()); }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) { refresh(event.getPlayer()); }

    @EventHandler
    public void onRemove(EntityRemoveEvent event) {
        if (!(event.getEntity() instanceof Player)) forgetTargets(Set.of(event.getEntity().getUniqueId()));
    }

    @EventHandler
    public void onUnload(EntitiesUnloadEvent event) {
        if (overrides.isEmpty()) return;
        Set<UUID> targets = new HashSet<>();
        for (var entity : event.getEntities()) {
            if (!(entity instanceof Player)) targets.add(entity.getUniqueId());
        }
        if (!targets.isEmpty()) forgetTargets(targets);
    }

    @Override
    public void close() {
        closed = true;
        PacketEvents.getAPI().getEventManager().unregisterListener(this);
        HandlerList.unregisterAll(this);
        overrides.forEach(
                (key, appearance) -> {
                    Player viewer = Bukkit.getPlayer(key.viewer());
                    var entity = Bukkit.getEntity(key.target());
                    if (viewer == null
                            || !(entity instanceof LivingEntity target)
                            || target.getEquipment() == null
                            || !target.getWorld().equals(viewer.getWorld())) return;
                    for (org.bukkit.inventory.EquipmentSlot slot :
                            org.bukkit.inventory.EquipmentSlot.values()) {
                        if (appearance.containsKey(packetSlot(slot)))
                            viewer.sendEquipmentChange(
                                    target, slot, target.getEquipment().getItem(slot));
                    }
                });
        overrides.clear();
        entityIds.clear();
    }
}
