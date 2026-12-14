package org.crebs.skpackets;

import com.github.shanebeee.skr.Registration;
import org.bstats.bukkit.Metrics;
import org.bukkit.plugin.java.JavaPlugin;
import org.crebs.skpackets.api.entity.PacketEntityManager;
import org.crebs.skpackets.api.simple.FakeBlockManager;
import org.crebs.skpackets.api.simple.FakeEquipmentManager;
import org.crebs.skpackets.api.simple.FakeInventoryManager;
import org.crebs.skpackets.api.simple.PlayerSkinRefresh;
import org.crebs.skpackets.api.team.PacketTeamManager;
import org.crebs.skpackets.api.update.UpdateChecker;
import org.crebs.skpackets.elements.ElementCounts;
import org.crebs.skpackets.elements.ElementRuntime;
import org.crebs.skpackets.elements.entity.EntityModule;
import org.crebs.skpackets.elements.general.GeneralModule;
import org.crebs.skpackets.elements.simple.SimpleModule;
import org.crebs.skpackets.elements.team.TeamModule;

public final class SkPackets extends JavaPlugin {
    private static final int BSTATS_PLUGIN_ID = 35259;
    private static SkPackets instance;

    private final PacketTeamManager packetTeams = new PacketTeamManager();
    private PacketEntityManager packetEntities;
    private FakeBlockManager fakeBlocks;
    private FakeInventoryManager fakeInventory;
    private FakeEquipmentManager fakeEquipment;
    private PlayerSkinRefresh skinRefresh;
    private ElementRuntime elementRuntime;
    private Registration registration;
    private UpdateChecker updateChecker;
    private Metrics metrics;

    public FakeEquipmentManager getFakeEquipment() {
        return fakeEquipment;
    }

    public FakeInventoryManager getFakeInventory() {
        return fakeInventory;
    }

    public FakeBlockManager getFakeBlocks() {
        return fakeBlocks;
    }

    public PacketTeamManager getPacketTeams() {
        return packetTeams;
    }

    public static SkPackets getInstance() {
        if (instance == null) {
            throw new IllegalStateException("skPackets is not enabled");
        }
        return instance;
    }

    public PacketEntityManager getPacketEntities() {
        if (packetEntities == null) {
            throw new IllegalStateException("skPackets is not enabled");
        }
        return packetEntities;
    }

    public Registration getRegistration() {
        return registration;
    }

    @Override
    public void onEnable() {
        packetEntities = new PacketEntityManager(this);
        instance = this;
        getServer().getPluginManager().registerEvents(packetTeams, this);
        elementRuntime = new ElementRuntime(this);
        fakeBlocks = new FakeBlockManager(this);
        fakeInventory = new FakeInventoryManager(this);
        skinRefresh = new PlayerSkinRefresh(this);
        fakeEquipment = new FakeEquipmentManager(this);
        registration = new Registration(getName(), true);
        registration.getAddon().loadModules(
                new GeneralModule(registration),
                new SimpleModule(registration),
                new EntityModule(registration),
                new TeamModule(registration));
        registration.finalizeRegistration();
        ElementCounts.log(registration, getServer().getConsoleSender());
        saveDefaultConfig();
        if (getConfig().getBoolean("bstats", true)) {
            metrics = new Metrics(this, BSTATS_PLUGIN_ID);
        }
        updateChecker = new UpdateChecker(this);
        updateChecker.start();
    }

    @Override
    public void onDisable() {
        if (metrics != null) {
            metrics.shutdown();
            metrics = null;
        }
        if (updateChecker != null) {
            updateChecker.close();
            updateChecker = null;
        }
        if (skinRefresh != null) {
            skinRefresh.close();
            skinRefresh = null;
        }
        if (fakeEquipment != null) {
            fakeEquipment.close();
            fakeEquipment = null;
        }
        if (fakeInventory != null) {
            fakeInventory.close();
            fakeInventory = null;
        }
        if (fakeBlocks != null) {
            fakeBlocks.close();
            fakeBlocks = null;
        }
        if (packetEntities != null) {
            packetEntities.close();
        }
        if (elementRuntime != null) {
            elementRuntime.close();
            elementRuntime = null;
        }
        packetTeams.clear();
        packetEntities = null;
        registration = null;
        instance = null;
    }
}
